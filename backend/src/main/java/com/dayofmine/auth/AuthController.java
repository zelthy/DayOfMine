package com.dayofmine.auth;

import com.dayofmine.user.UserRepository;
import jakarta.servlet.http.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class AuthController {
  private final AuthService auth;
  private final UserRepository users;
  private final RedisRateLimiter limiter;
  private final boolean secure;

  public AuthController(
      AuthService a,
      UserRepository u,
      RedisRateLimiter l,
      @Value("${app.cookie-secure}") boolean s) {
    auth = a;
    users = u;
    limiter = l;
    secure = s;
  }

  public record LoginRequest(@NotBlank String identity, @NotBlank String password) {}
  public record AccessResponse(String accessToken, java.time.Instant expiresAt, AuthService.UserView user) {}

  @PostMapping("/auth/login")
  AccessResponse login(@Valid @RequestBody LoginRequest body, HttpServletRequest req, HttpServletResponse res) {
    limiter.require("rate-limit:login:" + req.getRemoteAddr(), 10, Duration.ofMinutes(10));
    return write(auth.login(body.identity, body.password), res);
  }

  @PostMapping("/auth/refresh")
  AccessResponse refresh(@CookieValue(name = "refresh_token", required = false) String token, HttpServletResponse res) {
    if (token == null || token.isBlank()) {
      throw new IllegalArgumentException("缺少刷新令牌");
    }
    return write(auth.refresh(token), res);
  }

  @PostMapping("/auth/logout")
  void logout(
      @CookieValue(name = "refresh_token", required = false) String token,
      HttpServletResponse res) {
    auth.logout(token);
    res.addHeader("Set-Cookie", cookie("refresh_token", "", Duration.ZERO).toString());
  }

  @GetMapping("/users/me")
  AuthService.UserView me(Authentication a) {
    var u = users.findById(CurrentUser.id(a)).orElseThrow();
    return new AuthService.UserView(u.id, u.username, u.email, u.displayName, u.role);
  }

  private AccessResponse write(AuthService.Session s, HttpServletResponse res) {
    res.addHeader("Set-Cookie", cookie("refresh_token", s.refreshToken(), Duration.between(java.time.Instant.now(), s.refreshExpiresAt())).toString());
    return new AccessResponse(s.accessToken(), s.accessExpiresAt(), s.user());
  }

  private ResponseCookie cookie(String name, String v, Duration age) {
    return ResponseCookie.from(name, v).httpOnly(true).secure(secure).sameSite("Lax").path("/api/v1/auth").maxAge(age).build();
  }
}

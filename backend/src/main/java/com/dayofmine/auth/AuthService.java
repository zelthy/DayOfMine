package com.dayofmine.auth;

import com.dayofmine.user.*;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import java.time.*;
import org.springframework.security.authentication.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {
  private final UserRepository users;
  private final PasswordEncoder encoder;
  private final JwtService jwt;
  private final TokenStore tokens;
  private final AccountAccessPolicy access;

  public AuthService(
      UserRepository u,
      PasswordEncoder e,
      JwtService j,
      TokenStore t,
      AccountAccessPolicy access) {
    users = u;
    encoder = e;
    jwt = j;
    tokens = t;
    this.access = access;
  }

  public Session login(String identity, String password) {
    if (access.isSingleUser()) {
      User u = (identity != null && !identity.isBlank())
          ? users.findByUsernameIgnoreCaseOrEmailIgnoreCase(identity, identity)
              .orElseThrow(() -> new BadCredentialsException("密码不正确，请重试"))
          : users.findById(access.ownerId())
              .orElseThrow(() -> new BadCredentialsException("密码不正确，请重试"));
      if (!access.allows(u) || !encoder.matches(password, u.passwordHash)) {
        throw new BadCredentialsException("密码不正确，请重试");
      }
      return session(u);
    }
    if (identity == null || identity.isBlank()) {
      throw new BadCredentialsException("用户名或密码错误");
    }
    User u = users.findByUsernameIgnoreCaseOrEmailIgnoreCase(identity, identity)
        .orElseThrow(() -> new BadCredentialsException("用户名或密码错误"));
    if (!access.allows(u) || !encoder.matches(password, u.passwordHash)) {
      throw new BadCredentialsException("用户名或密码错误");
    }
    return session(u);
  }

  public Session refresh(String value) {
    Claims c;
    try {
      c = jwt.parse(value);
    } catch (Exception e) {
      throw new BadCredentialsException("刷新令牌无效或已过期");
    }
    if (!"refresh".equals(c.get("type", String.class))) {
      throw new BadCredentialsException("刷新令牌类型错误");
    }
    if (c.get("actor_id") != null) {
      throw new BadCredentialsException("会话无效");
    }
    Long uid = Long.valueOf(c.getSubject());
    if (!tokens.consume(uid, c.getId())) {
      throw new BadCredentialsException("会话已退出");
    }
    User target = users.findById(uid).orElseThrow(() -> new BadCredentialsException("用户不存在"));
    return session(target);
  }

  public void logout(String value) {
    if (value == null) return;
    try {
      Claims c = jwt.parse(value);
      tokens.revoke(Long.valueOf(c.getSubject()), c.getId());
    } catch (JwtException | IllegalArgumentException ignored) {
    }
  }

  private Session session(User u) {
    if (!access.allows(u)) {
      throw new BadCredentialsException("账号不可用");
    }
    UserPrincipal p = new UserPrincipal(u.id, u.username, u.passwordHash, u.role, u.enabled);
    var a = jwt.access(p);
    var r = jwt.refresh(p);
    tokens.save(u.id, r.id(), Duration.between(Instant.now(), r.expiresAt()));
    return new Session(
        a.value(),
        a.expiresAt(),
        r.value(),
        r.expiresAt(),
        new UserView(u.id, u.username, u.email, u.displayName, u.role));
  }

  public record UserView(Long id, String username, String email, String displayName, String role) {}
  public record Session(String accessToken, Instant accessExpiresAt, String refreshToken, Instant refreshExpiresAt, UserView user) {}
}

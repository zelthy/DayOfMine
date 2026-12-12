package com.dayofmine.auth;

import com.dayofmine.user.UserRepository;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {
  private final JwtService jwt;
  private final UserRepository users;
  private final AccountAccessPolicy access;

  public JwtAuthenticationFilter(JwtService j, UserRepository u, AccountAccessPolicy a) {
    jwt = j;
    users = u;
    access = a;
  }

  @Override
  protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
      throws ServletException, IOException {
    String h = req.getHeader("Authorization");
    if (h != null && h.startsWith("Bearer ")) {
      try {
        var c = jwt.parse(h.substring(7));
        if ("access".equals(c.get("type", String.class)) && c.get("actor_id") == null) {
          Long id = Long.valueOf(c.getSubject());
          users.findById(id).filter(access::allows).ifPresent(u -> {
            var p = new UserPrincipal(u.id, u.username, u.passwordHash, u.role, u.enabled);
            SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(p, null, p.getAuthorities()));
          });
        }
      } catch (Exception ignored) {
      }
    }
    chain.doFilter(req, res);
  }
}

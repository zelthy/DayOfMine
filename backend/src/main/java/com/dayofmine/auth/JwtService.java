package com.dayofmine.auth;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class JwtService {
  private final SecretKey key;
  private final long accessMinutes;
  private final long refreshDays;

  public JwtService(
      @Value("${app.jwt.secret}") String secret,
      @Value("${app.jwt.access-minutes}") long access,
      @Value("${app.jwt.refresh-days}") long refresh) {
    if (secret.length() < 32) {
      throw new IllegalStateException("JWT_SECRET 至少需要 32 个字符");
    }
    key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    accessMinutes = access;
    refreshDays = refresh;
  }

  public Token access(UserPrincipal u) {
    return issue(u, "access", Duration.ofMinutes(accessMinutes));
  }

  public Token refresh(UserPrincipal u) {
    return issue(u, "refresh", Duration.ofDays(refreshDays));
  }

  private Token issue(UserPrincipal u, String type, Duration ttl) {
    var now = Instant.now();
    var id = UUID.randomUUID().toString();
    var expiry = now.plus(ttl);
    String value = Jwts.builder()
        .id(id)
        .subject(u.id().toString())
        .claim("username", u.username())
        .claim("role", u.role())
        .claim("type", type)
        .issuedAt(Date.from(now))
        .expiration(Date.from(expiry))
        .signWith(key)
        .compact();
    return new Token(value, id, expiry);
  }

  public Claims parse(String token) {
    return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
  }

  public record Token(String value, String id, Instant expiresAt) {}
}

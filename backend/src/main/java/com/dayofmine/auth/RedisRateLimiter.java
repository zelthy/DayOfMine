package com.dayofmine.auth;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class RedisRateLimiter {
  private final StringRedisTemplate redis;
  private final boolean memory;
  private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

  public RedisRateLimiter(StringRedisTemplate redis, @Value("${app.rate-limiter:redis}") String mode) {
    this.redis = redis;
    this.memory = "memory".equals(mode);
  }

  public void require(String key, int limit, Duration ttl) {
    if (memory) {
      long now = System.currentTimeMillis();
      Window w = windows.compute(
          key,
          (k, v) -> v == null || v.expires < now ? new Window(1, now + ttl.toMillis()) : new Window(v.count + 1, v.expires));
      if (w.count > limit) {
        long retryAfter = Math.max(1L, (w.expires - now + 999) / 1000);
        throw new RateLimitExceededException("尝试次数过多，请稍后再试", retryAfter);
      }
      return;
    }
    try {
      Long n = redis.opsForValue().increment(key);
      if (n != null && n == 1) {
        redis.expire(key, ttl);
      }
      if (n != null && n > limit) {
        Long remain = redis.getExpire(key);
        long retryAfter = (remain != null && remain > 0) ? remain : Math.max(1L, ttl.toSeconds());
        throw new RateLimitExceededException("尝试次数过多，请稍后再试", retryAfter);
      }
    } catch (RateLimitExceededException e) {
      throw e;
    } catch (Exception e) {
      throw new IllegalStateException("限流服务暂不可用，请稍后重试");
    }
  }

  private record Window(int count, long expires) {}
}

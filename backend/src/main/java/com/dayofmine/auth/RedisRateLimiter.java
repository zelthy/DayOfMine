package com.dayofmine.auth;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class RedisRateLimiter {
  private final StringRedisTemplate redis; private final boolean memory; private final ConcurrentHashMap<String,Window> windows=new ConcurrentHashMap<>();
  public RedisRateLimiter(StringRedisTemplate redis,@Value("${app.rate-limiter:redis}")String mode){this.redis=redis;this.memory="memory".equals(mode);}
  public void require(String key,int limit,Duration ttl){
    if(memory){long now=System.currentTimeMillis();Window w=windows.compute(key,(k,v)->v==null||v.expires<now?new Window(1,now+ttl.toMillis()):new Window(v.count+1,v.expires));if(w.count>limit)throw new IllegalArgumentException("请求过于频繁，请稍后再试");return;}
    try{Long n=redis.opsForValue().increment(key); if(n!=null&&n==1)redis.expire(key,ttl); if(n!=null&&n>limit)throw new IllegalArgumentException("请求过于频繁，请稍后再试");}
    catch(IllegalArgumentException e){throw e;} catch(Exception e){throw new IllegalStateException("限流服务暂不可用，请稍后重试");}
  }
  private record Window(int count,long expires){}
}

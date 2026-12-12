package com.dayofmine.auth;

import java.time.Duration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component @ConditionalOnProperty(name="app.token-store",havingValue="redis",matchIfMissing=true)
public class RedisTokenStore implements TokenStore {
  private final StringRedisTemplate redis; public RedisTokenStore(StringRedisTemplate redis){this.redis=redis;}
  private String key(Long u,String id){return "auth:refresh:"+u+":"+id;}
  public void save(Long u,String id,Duration ttl){try{redis.opsForValue().set(key(u,id),"active",ttl);}catch(Exception e){throw new IllegalStateException("认证状态服务暂不可用，请稍后重试");}}
  public boolean consume(Long u,String id){try{return Boolean.TRUE.equals(redis.delete(key(u,id)));}catch(Exception e){throw new IllegalStateException("认证状态服务暂不可用，请重新登录");}}
  public void revoke(Long u,String id){try{redis.delete(key(u,id));}catch(Exception e){throw new IllegalStateException("认证状态服务暂不可用，退出失败");}}
}


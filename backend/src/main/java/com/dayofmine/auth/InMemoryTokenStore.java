package com.dayofmine.auth;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component @ConditionalOnProperty(name="app.token-store",havingValue="memory")
public class InMemoryTokenStore implements TokenStore {
  private final ConcurrentHashMap<String,Long> tokens=new ConcurrentHashMap<>(); private String key(Long u,String i){return u+":"+i;}
  public void save(Long u,String i,Duration ttl){tokens.put(key(u,i),System.currentTimeMillis()+ttl.toMillis());}
  public boolean consume(Long userId, String tokenId) {
    Long expiresAt = tokens.remove(key(userId, tokenId));
    return expiresAt != null && expiresAt > System.currentTimeMillis();
  }
  public void revoke(Long u,String i){tokens.remove(key(u,i));}
}


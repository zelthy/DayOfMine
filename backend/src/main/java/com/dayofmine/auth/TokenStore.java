package com.dayofmine.auth;

import java.time.Duration;

public interface TokenStore { void save(Long userId,String tokenId,Duration ttl); boolean consume(Long userId,String tokenId); void revoke(Long userId,String tokenId); }


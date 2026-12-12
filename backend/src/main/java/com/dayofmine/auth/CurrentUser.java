package com.dayofmine.auth;

import org.springframework.security.core.Authentication;

public final class CurrentUser {
  private CurrentUser() {}
  public static Long id(Authentication auth){
    if(auth==null || !(auth.getPrincipal() instanceof UserPrincipal p)) throw new IllegalArgumentException("未登录");
    return p.id();
  }
}


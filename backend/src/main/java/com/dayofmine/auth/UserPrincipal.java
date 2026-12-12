package com.dayofmine.auth;

import java.util.Collection;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

public record UserPrincipal(Long id,String username,String password,String role,boolean enabled) implements UserDetails {
  public Collection<? extends GrantedAuthority> getAuthorities(){ return java.util.List.of(new SimpleGrantedAuthority("ROLE_"+role)); }
  public boolean isAccountNonExpired(){return true;} public boolean isAccountNonLocked(){return true;} public boolean isCredentialsNonExpired(){return true;} public boolean isEnabled(){return enabled;}
  public String getUsername(){return username;} public String getPassword(){return password;}
}


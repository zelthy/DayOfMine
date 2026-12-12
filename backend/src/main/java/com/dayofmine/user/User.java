package com.dayofmine.user;

import com.dayofmine.common.BaseEntity;
import jakarta.persistence.*;

@Entity @Table(name="users")
public class User extends BaseEntity {
  @Column(nullable=false,unique=true,length=64) public String username;
  @Column(nullable=false,unique=true) public String email;
  @Column(name="password_hash",nullable=false) public String passwordHash;
  @Column(name="display_name",nullable=false,length=100) public String displayName;
  @Column(nullable=false,length=32) public String role="ADMIN";
  @Column(nullable=false) public boolean enabled=true;
}


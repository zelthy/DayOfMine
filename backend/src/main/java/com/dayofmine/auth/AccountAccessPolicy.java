package com.dayofmine.auth;

import com.dayofmine.user.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class AccountAccessPolicy {
  private final boolean singleUser;
  private final long ownerId;

  public AccountAccessPolicy(
      @Value("${app.single-user:true}") boolean singleUser,
      @Value("${app.owner-user-id:2}") long ownerId) {
    if (singleUser && ownerId <= 0) {
      throw new IllegalArgumentException("单人模式必须指定有效的 OWNER_USER_ID");
    }
    this.singleUser = singleUser;
    this.ownerId = ownerId;
  }

  public boolean isSingleUser() {
    return singleUser;
  }

  public long ownerId() {
    return ownerId;
  }

  public boolean allows(User user) {
    return user != null && user.enabled && (!singleUser || (user.id != null && user.id == ownerId));
  }
}

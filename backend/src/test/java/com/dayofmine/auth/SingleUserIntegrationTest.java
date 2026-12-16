package com.dayofmine.auth;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.dayofmine.user.*;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = {
    "app.single-user=true",
    "app.owner-user-id=2",
    "spring.datasource.url=jdbc:h2:mem:singleowner;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH"
})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SingleUserIntegrationTest {
  @Autowired WebApplicationContext context;
  @Autowired UserRepository users;
  @Autowired PasswordEncoder encoder;
  @Autowired ObjectMapper json;
  @Autowired JwtService jwt;
  @Autowired TokenStore tokens;

  MockMvc mvc;
  User owner, other;

  @BeforeAll
  void setup() {
    mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    other = create("other");
    owner = create("Yang");
    assertEquals(2L, owner.id);
  }

  User create(String name) {
    var u = new User();
    u.username = name;
    u.email = name + "@example.invalid";
    u.displayName = name;
    u.passwordHash = encoder.encode("StrongPass123!");
    u.role = "USER";
    return users.save(u);
  }

  UserPrincipal principal(User u) {
    return new UserPrincipal(u.id, u.username, u.passwordHash, u.role, true);
  }

  @Test
  void ownerCanLoginWithPasswordOnlyAndWrongPasswordIsRejected() throws Exception {
    mvc.perform(post("/api/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("password", "StrongPass123!"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.user.id").value(2))
        .andExpect(jsonPath("$.user.username").value("Yang"));

    mvc.perform(post("/api/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("password", "WrongPass999!"))))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void onlyOwnerCanLoginAndMultiAccountEndpointsAreRemoved() throws Exception {
    for (var u : new User[] { owner, other }) {
      mvc.perform(post("/api/v1/auth/login")
              .contentType(MediaType.APPLICATION_JSON)
              .content(json.writeValueAsString(Map.of("identity", u.username, "password", "StrongPass123!"))))
          .andExpect(u == owner ? status().isOk() : status().isUnauthorized());
    }
    mvc.perform(post("/api/v1/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"username\":\"blocked\",\"email\":\"blocked@example.com\",\"password\":\"StrongPass123!\",\"displayName\":\"blocked\"}"))
        .andExpect(status().is4xxClientError());
    assertEquals(2, users.count());
  }

  @Test
  void nonOwnerTokensAndAdminEndpointsAreRejected() throws Exception {
    mvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + jwt.access(principal(other)).value()))
        .andExpect(status().isForbidden());
    mvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + jwt.access(principal(owner)).value()))
        .andExpect(status().isOk());
    var refresh = jwt.refresh(principal(other));
    tokens.save(other.id, refresh.id(), Duration.ofMinutes(5));
    mvc.perform(post("/api/v1/auth/refresh").cookie(new jakarta.servlet.http.Cookie("refresh_token", refresh.value())))
        .andExpect(status().isUnauthorized());
    mvc.perform(post("/api/v1/admin/impersonation")
            .header("Authorization", "Bearer " + jwt.access(principal(owner)).value())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"userId\":1}"))
        .andExpect(status().is4xxClientError());
    mvc.perform(get("/api/v1/admin/users").header("Authorization", "Bearer " + jwt.access(principal(owner)).value()))
        .andExpect(status().is4xxClientError());
  }
}

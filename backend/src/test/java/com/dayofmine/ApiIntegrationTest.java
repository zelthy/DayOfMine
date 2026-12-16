package com.dayofmine;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.dayofmine.user.User;
import com.dayofmine.user.UserRepository;
import jakarta.servlet.http.Cookie;
import java.time.LocalDate;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@Sql(scripts = "/test-reference-data.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_CLASS)
class ApiIntegrationTest {
  static final AtomicInteger IP_SEQUENCE = new AtomicInteger(1);
  MockMvc mvc;
  @Autowired WebApplicationContext context;
  @Autowired UserRepository users;
  @Autowired PasswordEncoder encoder;
  @Autowired ObjectMapper json;
  @Autowired JdbcTemplate jdbc;
  String token;

  @BeforeEach
  void seed() throws Exception {
    mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    var u = new User();
    u.username = "tester-" + System.nanoTime();
    u.email = u.username + "@example.com";
    u.displayName = "测试用户";
    u.passwordHash = encoder.encode("StrongPass123!");
    users.save(u);
    token = login(u.username, "StrongPass123!").path("accessToken").asText();
  }

  JsonNode login(String identity, String password) throws Exception {
    MvcResult result = mvc.perform(post("/api/v1/auth/login")
            .with(request -> {
              request.setRemoteAddr("10.0.0." + IP_SEQUENCE.getAndIncrement());
              return request;
            })
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("identity", identity, "password", password))))
        .andReturn();
    return json.readTree(result.getResponse().getContentAsString());
  }

  MvcResult postJson(String path, Object body) throws Exception {
    return mvc.perform(post(path).header("Authorization", "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)))
        .andExpect(status().isCreated()).andReturn();
  }

  long createDirection() throws Exception {
    return json.readTree(postJson("/api/v1/study-directions",
        Map.of("name", "Java 后端", "goal", "掌握 Spring Boot")).getResponse().getContentAsString())
        .path("id").asLong();
  }

  @Test void loginSuccessAndBcrypt() {
    var user = users.findAll().getLast();
    Assertions.assertTrue(encoder.matches("StrongPass123!", user.passwordHash));
    Assertions.assertFalse(token.isBlank());
  }

  @Test void loginFailure() throws Exception {
    mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
            .content("{\"identity\":\"missing\",\"password\":\"wrong\"}"))
        .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("AUTH_FAILED"));
  }

  @Test void protectedEndpointRejectsAnonymous() throws Exception {
    mvc.perform(get("/api/v1/study-directions")).andExpect(status().isForbidden());
    mvc.perform(get("/api/v1/exports/job-applications.csv")).andExpect(status().isForbidden());
  }

  @Test void currentUserRefreshAndLogout() throws Exception {
    mvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + token))
        .andExpect(status().isOk()).andExpect(jsonPath("$.displayName").value("测试用户"));
    User user = users.findAll().getLast();
    MvcResult loggedIn = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("identity", user.username, "password", "StrongPass123!"))))
        .andExpect(status().isOk()).andReturn();
    Cookie refresh = loggedIn.getResponse().getCookie("refresh_token");
    Assertions.assertNotNull(refresh);
    mvc.perform(post("/api/v1/auth/refresh").cookie(refresh)).andExpect(status().isOk())
        .andExpect(jsonPath("$.accessToken").isNotEmpty());
    mvc.perform(post("/api/v1/auth/logout").cookie(refresh)).andExpect(status().isOk());
    mvc.perform(post("/api/v1/auth/refresh").cookie(refresh)).andExpect(status().isUnauthorized());
  }

  @Test void studyPlanLifecycleAndDashboard() throws Exception {
    long directionId = createDirection();
    String resources = "[{\"title\":\"Spring 文档\",\"url\":\"https://spring.io/projects/spring-boot\"}]";
    String legacyResources = resources.replace("}]", ",\"scope\":\"P1–20\"}]");
    long planId = json.readTree(postJson("/api/v1/study-plans",
        Map.of("directionId", directionId, "title", "四周计划", "status", "IN_PROGRESS",
            "priority", "HIGH", "progress", 10, "resources", legacyResources))
        .getResponse().getContentAsString()).path("id").asLong();
    String resourcesQuery = "SELECT resources FROM study_plans WHERE id = ?";
    Assertions.assertEquals(resources, jdbc.queryForObject(resourcesQuery, String.class, planId));

    jdbc.update("UPDATE study_plans SET resources = ? WHERE id = ?", legacyResources, planId);
    mvc.perform(get("/api/v1/study-plans").header("Authorization", "Bearer " + token))
        .andExpect(status().isOk()).andExpect(jsonPath("$[0].resources").value(resources));
    Assertions.assertEquals(legacyResources, jdbc.queryForObject(resourcesQuery, String.class, planId));

    mvc.perform(put("/api/v1/study-plans/{id}", planId).header("Authorization", "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of(
                "directionId", directionId, "title", "实现 JWT", "status", "COMPLETED",
                "priority", "HIGH", "progress", 100, "resources", legacyResources))))
        .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COMPLETED"))
        .andExpect(jsonPath("$.progress").value(100)).andExpect(jsonPath("$.resources").value(resources));
    Assertions.assertEquals(resources, jdbc.queryForObject(resourcesQuery, String.class, planId));
    mvc.perform(get("/api/v1/study-plans").header("Authorization", "Bearer " + token))
        .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(planId))
        .andExpect(jsonPath("$[0].title").value("实现 JWT"));
    mvc.perform(get("/api/v1/dashboard").header("Authorization", "Bearer " + token))
        .andExpect(status().isOk()).andExpect(jsonPath("$.applications").value(0));
    mvc.perform(delete("/api/v1/study-directions/{id}", directionId)
            .header("Authorization", "Bearer " + token)).andExpect(status().isOk());
    mvc.perform(get("/api/v1/study-plans").header("Authorization", "Bearer " + token))
        .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
  }

  @Test void dashboardOverviewOmitsDetailsAndKeepsDefaultResponse() throws Exception {
    postJson("/api/v1/job-applications", Map.of(
        "companyName", "Dashboard test", "positionName", "Engineer", "recruitmentType", "SOCIAL",
        "statusCode", "FAVORITE", "priority", "HIGH", "followUpDate", LocalDate.now().plusDays(2).toString()));

    mvc.perform(get("/api/v1/dashboard").header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.applications").value(1))
        .andExpect(jsonPath("$.followUps[0].companyName").value("Dashboard test"))
        .andExpect(jsonPath("$.activities").isNotEmpty());

    mvc.perform(get("/api/v1/dashboard").param("includeDetails", "false")
        .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.applications").value(1))
        .andExpect(jsonPath("$.jobFunnel.FAVORITE").value(1))
        .andExpect(jsonPath("$.followUps").doesNotHaveJsonPath())
        .andExpect(jsonPath("$.activities").doesNotHaveJsonPath());
  }

  @Test void jobStatusHistoryInterviewAndCsv() throws Exception {
    postJson("/api/v1/application-statuses",
        Map.of("code", "TECH_INTERVIEW", "name", "技术面", "color", "#2563eb", "sortOrder", 10));
    JsonNode job = json.readTree(postJson("/api/v1/job-applications", Map.of(
        "companyName", "示例科技", "positionName", "Java 工程师", "recruitmentType", "SOCIAL",
        "statusCode", "FAVORITE", "priority", "HIGH")).getResponse().getContentAsString());
    long jobId = job.path("id").asLong();
    mvc.perform(patch("/api/v1/job-applications/{id}/status", jobId)
            .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("statusCode", "TECH_INTERVIEW",
                "version", job.path("version").asLong(), "note", "进入技术面"))))
        .andExpect(status().isOk()).andExpect(jsonPath("$.statusCode").value("TECH_INTERVIEW"));
    mvc.perform(get("/api/v1/job-applications/{id}/status-history", jobId)
            .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk()).andExpect(jsonPath("$[0].toStatus").value("TECH_INTERVIEW"));
    mvc.perform(get("/api/v1/interview-options").header("Authorization", "Bearer " + token)).andExpect(status().isOk());
    postJson("/api/v1/interviews", Map.of("applicationId", jobId, "roundStageCode", "INTERVIEW_1",
        "formatCode", "VIDEO", "interviewTypeCode", "TECHNICAL", "questions", "事务传播", "score", 8));
    mvc.perform(get("/api/v1/interviews").param("applicationId", String.valueOf(jobId))
            .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk()).andExpect(jsonPath("$[0].roundName").value("一面"));
    mvc.perform(get("/api/v1/exports/job-applications.csv").header("Authorization", "Bearer " + token))
        .andExpect(status().isOk()).andExpect(content().string(containsString("示例科技")));
  }

  @Test void studyMovePreservesNotesResourcesAndNormalizesBothDirections() throws Exception {
    long sourceId = createDirection();
    long targetId = createDirection();
    String resources = "[{\"title\":\"文档\",\"url\":\"https://spring.io\"}]";
    long first = json.readTree(postJson("/api/v1/study-plans", Map.of("directionId", sourceId,
        "title", "移动计划", "notes", "保留备注", "resources", resources))
        .getResponse().getContentAsString()).path("id").asLong();
    long second = json.readTree(postJson("/api/v1/study-plans", Map.of("directionId", sourceId,
        "title", "源方向保留计划")).getResponse().getContentAsString()).path("id").asLong();
    long target = json.readTree(postJson("/api/v1/study-plans", Map.of("directionId", targetId,
        "title", "目标原有计划")).getResponse().getContentAsString()).path("id").asLong();
    mvc.perform(patch("/api/v1/study-plans/{id}/move", first).header("Authorization", "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("directionId", targetId, "sortOrder", 0))))
        .andExpect(status().isOk()).andExpect(jsonPath("$.directionId").value(targetId))
        .andExpect(jsonPath("$.notes").value("保留备注")).andExpect(jsonPath("$.resources").value(resources));
    JsonNode plans = json.readTree(mvc.perform(get("/api/v1/study-plans")
            .header("Authorization", "Bearer " + token)).andExpect(status().isOk())
        .andReturn().getResponse().getContentAsString());
    for (JsonNode plan : plans) {
      long id = plan.path("id").asLong();
      Assertions.assertEquals(id == second ? sourceId : targetId, plan.path("directionId").asLong());
      Assertions.assertEquals(id == target ? 1 : 0, plan.path("sortOrder").asInt());
    }
    Assertions.assertEquals(3, plans.size());
  }

  @Test void migratedWaitingStatusWorksAndUnknownStatusStillFails() throws Exception {
    mvc.perform(get("/api/v1/application-statuses").header("Authorization", "Bearer " + token))
        .andExpect(status().isOk()).andExpect(jsonPath("$[*].code", org.hamcrest.Matchers.hasItem("WAITING")));
    JsonNode job = json.readTree(postJson("/api/v1/job-applications", Map.of("companyName", "状态测试",
        "positionName", "Java", "recruitmentType", "SOCIAL", "statusCode", "WAITING"))
        .getResponse().getContentAsString());
    mvc.perform(patch("/api/v1/job-applications/{id}/status", job.path("id").asLong())
            .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("statusCode", "UNKNOWN_STATUS", "version", job.path("version").asLong()))))
        .andExpect(status().isBadRequest());
    mvc.perform(get("/api/v1/job-applications").header("Authorization", "Bearer " + token))
        .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(job.path("id").asLong()))
        .andExpect(jsonPath("$.content[0].statusCode").value("WAITING"));
  }

  @Test void crossUserCannotModifyResource() throws Exception {
    long directionId = createDirection();
    var other = new User();
    other.username = "other-" + System.nanoTime();
    other.email = other.username + "@example.com";
    other.displayName = "其他用户";
    other.passwordHash = encoder.encode("OtherPass123!");
    users.save(other);
    String otherToken = login(other.username, "OtherPass123!").path("accessToken").asText();
    mvc.perform(put("/api/v1/study-directions/{id}", directionId)
            .header("Authorization", "Bearer " + otherToken).contentType(MediaType.APPLICATION_JSON)
            .content("{\"name\":\"越权修改\"}"))
        .andExpect(status().isNotFound());
  }
}

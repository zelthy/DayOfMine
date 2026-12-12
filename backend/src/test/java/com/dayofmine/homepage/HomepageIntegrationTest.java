package com.dayofmine.homepage;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.dayofmine.auth.*;
import com.dayofmine.user.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.*;
import tools.jackson.databind.node.*;

@SpringBootTest
class HomepageIntegrationTest {
 @Autowired WebApplicationContext context;
 @Autowired UserRepository users;
 @Autowired JwtService jwt;
 @Autowired ObjectMapper json;
 MockMvc mvc;User owner;String token;
 @BeforeEach void setup(){mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();owner=newUser();token=token(owner);}
 User newUser(){var u=new User();u.username="homepage-"+UUID.randomUUID();u.email=u.username+"@example.invalid";u.displayName="测试";u.passwordHash="unused";u.role="USER";return users.save(u);}
 String token(User u){return jwt.access(new UserPrincipal(u.id,u.username,u.passwordHash,u.role,u.enabled)).value();}
 ObjectNode document()throws Exception{return (ObjectNode)json.readTree("{\"posts\":[{\"id\":\"post-test\",\"title\":\"跨设备文章\",\"summary\":\"\",\"body\":\"# 正文\\n![图](assets/test.png)\",\"category\":\"开发笔记\",\"tags\":[],\"date\":\"2026-11-24\",\"draft\":true,\"attachments\":[]}],\"categories\":[\"开发笔记\"],\"projects\":[],\"links\":[]}");}
 String payload(long revision,String mutation,JsonNode data){return json.writeValueAsString(Map.of("revision",revision,"mutationId",mutation,"data",data));}
 ResultActions save(String t,long rev,String mutation,JsonNode data)throws Exception{return mvc.perform(put("/api/v1/homepage").header("Authorization","Bearer "+t).contentType(MediaType.APPLICATION_JSON).content(payload(rev,mutation,data)));}
 ResultActions upload(String t,String id,byte[] bytes)throws Exception{return mvc.perform(multipart("/api/v1/homepage/assets/{id}",id).file(new MockMultipartFile("file","image.png","image/png",bytes)).with(r->{r.setMethod("PUT");return r;}).header("Authorization","Bearer "+t));}
 @Test void persistsArticlesAndBinaryAttachmentsAcrossSessionsAndRejectsStaleWrites()throws Exception{
  String id=UUID.randomUUID().toString();byte[] bytes={0,1,2,3,(byte)255};
  upload(token,id,bytes).andExpect(status().isNoContent());upload(token,id,bytes).andExpect(status().isNoContent());
  var d=document();((ArrayNode)d.path("posts").get(0).path("attachments")).add(json.valueToTree(Map.of("id",id,"name","test.png","path","assets/test.png","type","image/png","size",bytes.length)));
  String mutation=UUID.randomUUID().toString();save(token,0,mutation,d).andExpect(status().isOk()).andExpect(jsonPath("$.revision").value(1));
  save(token,0,mutation,d).andExpect(status().isOk()).andExpect(jsonPath("$.revision").value(1));
  String anotherSession=token(owner);
  mvc.perform(get("/api/v1/homepage").header("Authorization","Bearer "+anotherSession)).andExpect(status().isOk()).andExpect(jsonPath("$.data.posts[0].title").value("跨设备文章"));
  mvc.perform(get("/api/v1/homepage/assets/{id}",id).header("Authorization","Bearer "+anotherSession)).andExpect(status().isOk()).andExpect(content().bytes(bytes)).andExpect(header().string("Content-Disposition","attachment"));
  ((ObjectNode)d.path("posts").get(0)).put("body","第二台设备修改");save(anotherSession,1,UUID.randomUUID().toString(),d).andExpect(status().isOk()).andExpect(jsonPath("$.revision").value(2));
  save(token,1,UUID.randomUUID().toString(),document()).andExpect(status().isConflict());
  mvc.perform(get("/api/v1/homepage").header("Authorization","Bearer "+token)).andExpect(jsonPath("$.data.posts[0].body").value("第二台设备修改"));
  upload(token,id,new byte[]{9}).andExpect(status().isConflict());
 }
 @Test void enforcesAuthenticationAndOwnershipForMetadataAndFiles()throws Exception{
  String id=UUID.randomUUID().toString();upload(token,id,new byte[]{1}).andExpect(status().isNoContent());
  String other=token(newUser());
  mvc.perform(get("/api/v1/homepage")).andExpect(status().isForbidden());
  mvc.perform(get("/api/v1/homepage/assets/{id}",id)).andExpect(status().isForbidden());
  mvc.perform(get("/api/v1/homepage/assets/{id}",id).header("Authorization","Bearer "+other)).andExpect(status().isNotFound());
  upload(other,id,new byte[]{1}).andExpect(status().isNotFound());
  var d=document();((ArrayNode)d.path("posts").get(0).path("attachments")).add(json.valueToTree(Map.of("id",id,"name","a","path","assets/a","type","text/plain","size",1)));
  save(other,0,UUID.randomUUID().toString(),d).andExpect(status().isBadRequest());
  mvc.perform(get("/api/v1/homepage").header("Authorization","Bearer "+other)).andExpect(jsonPath("$.data.posts").isEmpty());
 }
 @Test void validatesAssetLimitsAndUnsafeLinks()throws Exception{
  upload(token,UUID.randomUUID().toString(),new byte[HomepageService.MAX_ASSET_BYTES+1]).andExpect(status().isPayloadTooLarge());
  var d=document();((ArrayNode)d.path("projects")).add(json.valueToTree(Map.of("id","x","name","x","url","javascript:alert(1)")));
  save(token,0,UUID.randomUUID().toString(),d).andExpect(status().isBadRequest());
  save(token,0,"not-a-uuid",document()).andExpect(status().isBadRequest());
 }
 @Test void migrationCreatesStorageTables()throws Exception{
  try(var c=java.sql.DriverManager.getConnection("jdbc:h2:mem:homepage_migration;MODE=MySQL","sa","");var stmt=c.createStatement()){
   stmt.execute("CREATE TABLE users (id BIGINT PRIMARY KEY)");
   String ddl=new String(getClass().getResourceAsStream("/db/migration/V40__add_homepage_storage.sql").readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);
   for(String sql:ddl.split(";"))if(!sql.isBlank())stmt.execute(sql);
   stmt.executeQuery("SELECT * FROM homepage_assets");stmt.executeQuery("SELECT * FROM homepage_states");
  }
 }
}

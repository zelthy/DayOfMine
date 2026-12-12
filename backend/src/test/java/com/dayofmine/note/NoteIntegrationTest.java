package com.dayofmine.note;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.dayofmine.user.User;
import com.dayofmine.user.UserRepository;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.JsonNode;

@SpringBootTest
class NoteIntegrationTest {
    @Autowired WebApplicationContext context;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired ObjectMapper json;
    MockMvc mvc;
    String token;
    @BeforeEach void setup() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        token = newToken();
    }
    String newToken() throws Exception {
        User user = new User();user.username="notes-"+System.nanoTime();user.email=user.username+"@example.com";
        user.displayName="笔记测试";user.passwordHash=encoder.encode("StrongPass123!");users.save(user);
        String result=mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("identity",user.username,"password","StrongPass123!"))))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(result).path("accessToken").asText();
    }
    Map<String,Object> input(long version, boolean pinned, boolean archived, boolean deleted) {
        return Map.of("title","一个想法","body","第一行\n第二行","pinned",pinned,
            "archived",archived,"deleted",deleted,"version",version);
    }
    JsonNode create() throws Exception {
        return json.readTree(mvc.perform(post("/api/v1/notes").header("Authorization","Bearer "+token)
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(input(0,false,false,false))))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.category").doesNotExist()).andReturn().getResponse().getContentAsString());
    }
    JsonNode update(long id, long version, boolean pinned, boolean archived, boolean deleted) throws Exception {
        return json.readTree(mvc.perform(put("/api/v1/notes/{id}",id).header("Authorization","Bearer "+token)
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(input(version,pinned,archived,deleted))))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }
    @Test void acceptsLegacyClientsWithoutReturningClassification() throws Exception {
        var legacy = new java.util.HashMap<>(input(0,false,false,false));
        legacy.put("category", "学习笔记");
        mvc.perform(post("/api/v1/notes").header("Authorization","Bearer "+token)
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(legacy)))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.category").doesNotExist());
    }
    @Test void lifecycleAndMultilinePersistence() throws Exception {
        JsonNode note=create();long id=note.path("id").asLong();
        note=update(id,note.path("version").asLong(),true,true,false);
        note=update(id,note.path("version").asLong(),true,true,true);
        note=update(id,note.path("version").asLong(),true,false,false);
        mvc.perform(get("/api/v1/notes").header("Authorization","Bearer "+token))
            .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(id))
            .andExpect(jsonPath("$[0].body").value("第一行\n第二行"))
            .andExpect(jsonPath("$[0].pinned").value(true)).andExpect(jsonPath("$[0].deleted").value(false));
    }
    @Test void accountsCannotReadOrOverwriteEachOthersNotes() throws Exception {
        JsonNode note=create();String other=newToken();
        mvc.perform(get("/api/v1/notes").header("Authorization","Bearer "+other))
            .andExpect(status().isOk()).andExpect(content().json("[]"));
        mvc.perform(put("/api/v1/notes/{id}",note.path("id").asLong()).header("Authorization","Bearer "+other)
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(input(0,false,false,false))))
            .andExpect(status().isNotFound());
    }
    @Test void rejectsStaleVersionsAndInvalidInput() throws Exception {
        JsonNode note=create();long id=note.path("id").asLong();long version=note.path("version").asLong();
        update(id,version,true,false,false);
        mvc.perform(put("/api/v1/notes/{id}",id).header("Authorization","Bearer "+token)
            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(input(version,false,false,false))))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("NOTE_CONFLICT"));
        mvc.perform(post("/api/v1/notes").header("Authorization","Bearer "+token)
            .contentType(MediaType.APPLICATION_JSON).content("{\"title\":null,\"body\":\"x\",\"pinned\":false,\"archived\":false,\"deleted\":false}"))
            .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/notes")).andExpect(status().isForbidden());
    }
    @Test void permanentDeletionRequiresTrashAndCurrentVersion() throws Exception {
        JsonNode note=create();long id=note.path("id").asLong();long version=note.path("version").asLong();
        mvc.perform(delete("/api/v1/notes/{id}",id).param("version",String.valueOf(version)).header("Authorization","Bearer "+token))
            .andExpect(status().isBadRequest());
        note=update(id,version,false,false,true);
        mvc.perform(delete("/api/v1/notes/{id}",id).param("version",String.valueOf(version)).header("Authorization","Bearer "+token))
            .andExpect(status().isConflict());
        mvc.perform(delete("/api/v1/notes/{id}",id).param("version",note.path("version").asText()).header("Authorization","Bearer "+token))
            .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/notes").header("Authorization","Bearer "+token))
            .andExpect(status().isOk()).andExpect(content().json("[]"));
        mvc.perform(delete("/api/v1/notes/{id}",id).param("version",note.path("version").asText()).header("Authorization","Bearer "+token))
            .andExpect(status().isNotFound());
    }
    @Test void permanentDeletionCannotCrossAccountsOrDeleteRestoredNotes() throws Exception {
        JsonNode note=create();long id=note.path("id").asLong();
        note=update(id,note.path("version").asLong(),false,false,true);
        String trashVersion=note.path("version").asText();String other=newToken();
        mvc.perform(delete("/api/v1/notes/{id}",id).param("version",trashVersion).header("Authorization","Bearer "+other))
            .andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/notes/{id}",id).param("version",trashVersion)).andExpect(status().isForbidden());
        note=update(id,note.path("version").asLong(),false,false,false);
        mvc.perform(delete("/api/v1/notes/{id}",id).param("version",trashVersion).header("Authorization","Bearer "+token))
            .andExpect(status().isConflict());
        mvc.perform(delete("/api/v1/notes/{id}",id).param("version",note.path("version").asText()).header("Authorization","Bearer "+token))
            .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/notes").header("Authorization","Bearer "+token))
            .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(id)).andExpect(jsonPath("$[0].deleted").value(false));
    }
}

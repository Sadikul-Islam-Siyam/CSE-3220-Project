package edu.kuet.returnloop.identity;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.kuet.returnloop.shared.DatabaseTest;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

class AuthControllerIT extends DatabaseTest {
    @Autowired MockMvc web;
    @Autowired ObjectMapper json;

    @Test void registersBuyer() throws Exception {
        web.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(credentials()))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.role").value("BUYER"));
    }

    @Test void rejectsDuplicateRegistration() throws Exception {
        String body = credentials();
        web.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());
        web.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict());
    }

    @Test void rejectsInvalidLogin() throws Exception {
        web.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(credentials()))
                .andExpect(status().isUnauthorized());
    }

    @Test void logoutRevokesTheToken() throws Exception {
        String body = credentials();
        web.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());
        String result = web.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String bearer = "Bearer " + json.readTree(result).get("token").asText();
        web.perform(get("/api/v1/auth/me").header("Authorization", bearer)).andExpect(status().isOk());
        web.perform(post("/api/v1/auth/sellers").header("Authorization", bearer)
                .contentType(MediaType.APPLICATION_JSON).content(credentials())).andExpect(status().isForbidden());
        web.perform(post("/api/v1/auth/logout").header("Authorization", bearer)).andExpect(status().isNoContent());
        web.perform(get("/api/v1/auth/me").header("Authorization", bearer)).andExpect(status().isUnauthorized());
    }

    private String credentials() throws Exception {
        return json.writeValueAsString(Map.of("email", UUID.randomUUID() + "@example.org", "password", "password-123"));
    }
}

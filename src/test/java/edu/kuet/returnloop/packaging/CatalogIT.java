package edu.kuet.returnloop.packaging;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import edu.kuet.returnloop.shared.DatabaseTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

class CatalogIT extends DatabaseTest {
    @Autowired MockMvc web;

    @Test void listsContainerTypesPublicly() throws Exception {
        web.perform(get("/api/v1/container-types")).andExpect(status().isOk()).andExpect(jsonPath("$").isArray());
    }

    @Test void buyerCannotCreateType() throws Exception {
        web.perform(post("/api/v1/container-types").with(user("buyer").roles("BUYER"))
                .contentType(MediaType.APPLICATION_JSON).content(body(5))).andExpect(status().isForbidden());
    }

    @Test void rejectsZeroDeposit() throws Exception {
        web.perform(post("/api/v1/container-types").with(user("admin").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content(body(0))).andExpect(status().isBadRequest());
    }

    @Test void adminCreatesAndReadsType() throws Exception {
        String response = web.perform(post("/api/v1/container-types").with(user("admin").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content(body(5)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = new com.fasterxml.jackson.databind.ObjectMapper().readTree(response).get("id").asLong();
        web.perform(get("/api/v1/container-types/{id}", id))
                .andExpect(status().isOk()).andExpect(jsonPath("$.deposit").value(5));
    }

    private String body(int deposit) {
        return """
                {"name":"%s","deposit":%d,"dailyFee":1,"maxDays":5}
                """.formatted(UUID.randomUUID(), deposit);
    }
}

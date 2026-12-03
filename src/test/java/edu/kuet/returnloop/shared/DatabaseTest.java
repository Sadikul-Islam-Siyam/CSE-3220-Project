package edu.kuet.returnloop.shared;

import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
@AutoConfigureMockMvc
public abstract class DatabaseTest {
    @DynamicPropertySource
    static void config(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> required("TEST_DB_URL"));
        registry.add("spring.datasource.username", () -> required("TEST_DB_USER"));
        registry.add("spring.datasource.password", () -> required("TEST_DB_PASSWORD"));
        registry.add("returnloop.jwt-secret", () -> "disposable-integration-test-signing-key-only");
        registry.add("returnloop.admin-email", () -> "");
        registry.add("returnloop.admin-password", () -> "");
    }

    private static String required(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) throw new IllegalStateException("Set " + name + " for mvn verify");
        return value;
    }
}

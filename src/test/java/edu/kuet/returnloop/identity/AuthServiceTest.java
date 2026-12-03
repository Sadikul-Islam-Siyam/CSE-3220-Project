package edu.kuet.returnloop.identity;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.server.ResponseStatusException;

class AuthServiceTest {
    @Test void normalizesEmail() { assertEquals("buyer@example.org", AuthService.normalize(" Buyer@Example.ORG ")); }

    @ParameterizedTest @ValueSource(strings={"short", "", "এএএএএএএএএএএএএএএএএএএএএএএএএ"})
    void rejectsInvalidPassword(String input) {
        assertThrows(ResponseStatusException.class, () -> AuthService.validatePassword(input));
    }

    @Test void acceptsValidPassword() {
        assertDoesNotThrow(() -> AuthService.validatePassword("demo-password"));
    }

    @Test void invalidTokenDoesNotReachDatabase() {
        JdbcClient db = mock(JdbcClient.class);
        AuthService auth = new AuthService(mock(Users.class), db, "01234567890123456789012345678901");
        assertEquals(Optional.empty(), auth.verify("invalid"));
        verifyNoInteractions(db);
    }

    @Test void encodesPasswordBeforePersisting() {
        Users users = mock(Users.class);
        when(users.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        AuthService auth = new AuthService(users, mock(JdbcClient.class), "01234567890123456789012345678901");
        User user = auth.create("a@example.org", "password-123", "BUYER");
        assertTrue(user.passwordHash.startsWith("$2"));
        assertNotEquals("password-123", user.passwordHash);
    }
}

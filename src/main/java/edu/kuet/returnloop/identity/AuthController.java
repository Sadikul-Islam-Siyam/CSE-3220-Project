package edu.kuet.returnloop.identity;

import edu.kuet.returnloop.shared.Ports.Account;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
class AuthController {
    record Credentials(@NotBlank @Email @Size(max = 254) String email, @NotBlank String password) {}

    private final AuthService auth;

    AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, Object> register(@Valid @RequestBody Credentials input) {
        return account(auth.create(input.email(), input.password(), "BUYER"));
    }

    @PostMapping("/sellers")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, Object> seller(@Valid @RequestBody Credentials input) {
        return account(auth.create(input.email(), input.password(), "SELLER"));
    }

    @PostMapping("/login")
    Map<String, String> login(@Valid @RequestBody Credentials input) {
        return Map.of("token", auth.login(input.email(), input.password()));
    }

    @GetMapping("/me")
    Map<String, Object> me(@AuthenticationPrincipal Account account) {
        return Map.of("id", account.id(), "role", account.role());
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@AuthenticationPrincipal Account account) {
        auth.logout(account);
    }

    private Map<String, Object> account(User user) {
        return Map.of("id", user.id, "role", user.role);
    }
}

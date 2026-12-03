package edu.kuet.returnloop.identity;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.*;

@Configuration
class AdminBootstrap {
    @Bean
    ApplicationRunner admin(AuthService auth, Users users,
            @Value("${returnloop.admin-email}") String email,
            @Value("${returnloop.admin-password}") String password) {
        return args -> {
            if (email.isBlank() && password.isBlank()) return;
            if (email.isBlank() || password.isBlank()) throw new IllegalArgumentException("Set both admin variables");
            var existing = users.findByEmail(AuthService.normalize(email));
            if (existing.isEmpty()) auth.create(email, password, "ADMIN");
            else if (!existing.get().role.equals("ADMIN"))
                throw new IllegalStateException("Bootstrap email belongs to a non-admin account");
        };
    }
}

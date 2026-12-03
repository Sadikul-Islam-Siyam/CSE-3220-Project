package edu.kuet.returnloop.shared;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;

@Configuration
@EnableMethodSecurity
class Security {
    @Bean
    SecurityFilterChain chain(HttpSecurity http, ObjectProvider<Ports.Tokens> tokens) throws Exception {
        return http.csrf(csrf -> csrf.disable())
                .logout(logout -> logout.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, failure) -> problem(response, 401, "Authentication required"))
                        .accessDeniedHandler((request, response, failure) -> problem(response, 403, "Access denied")))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/register", "/api/v1/auth/login").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/container-types", "/api/v1/container-types/*").permitAll()
                        .requestMatchers("/api/**").authenticated()
                        .requestMatchers("/", "/index.html", "/assets/**", "/actuator/health", "/error").permitAll()
                        .anyRequest().denyAll())
                .addFilterBefore(new OncePerRequestFilter() {
                    @Override
                    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                            FilterChain chain) throws ServletException, IOException {
                        String header = request.getHeader("Authorization");
                        Ports.Tokens verifier = tokens.getIfAvailable();
                        if (header != null && header.startsWith("Bearer ") && verifier != null) {
                            verifier.verify(header.substring(7)).ifPresent(account ->
                                    SecurityContextHolder.getContext().setAuthentication(
                                            UsernamePasswordAuthenticationToken.authenticated(account, null,
                                                    List.of(new SimpleGrantedAuthority("ROLE_" + account.role())))));
                        }
                        chain.doFilter(request, response);
                    }
                }, UsernamePasswordAuthenticationFilter.class).build();
    }

    private static void problem(HttpServletResponse response, int code, String title) throws IOException {
        response.setStatus(code);
        response.setContentType("application/problem+json");
        response.getWriter().write("{\"status\":" + code + ",\"title\":\"" + title + "\"}");
    }
}

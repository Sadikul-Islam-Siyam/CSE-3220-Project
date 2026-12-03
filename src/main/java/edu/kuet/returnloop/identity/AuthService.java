package edu.kuet.returnloop.identity;

import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.*;
import com.nimbusds.jwt.*;
import edu.kuet.returnloop.shared.Ports;
import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class AuthService implements Ports.Tokens {
    private static final String ISSUER = "returnloop";
    private final Users users;
    private final JdbcClient db;
    private final byte[] key;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(12);

    AuthService(Users users, JdbcClient db, @Value("${returnloop.jwt-secret}") String secret) {
        this.users = users;
        this.db = db;
        this.key = secret.getBytes(StandardCharsets.UTF_8);
        if (key.length < 32) throw new IllegalArgumentException("JWT_SECRET needs at least 32 bytes");
    }

    User create(String email, String password, String role) {
        validatePassword(password);
        return users.saveAndFlush(new User(normalize(email), encoder.encode(password), role));
    }

    @Transactional
    String login(String email, String password) {
        validatePassword(password);
        User user = users.findByEmail(normalize(email)).orElseThrow(AuthService::unauthorized);
        if (!encoder.matches(password, user.passwordHash)) throw unauthorized();

        UUID session = UUID.randomUUID();
        Instant expires = Instant.now().plusSeconds(3600);
        db.sql("DELETE FROM identity_sessions WHERE expires_at <= now()").update();
        db.sql("INSERT INTO identity_sessions VALUES (:id,:user,:expires)")
                .param("id", session).param("user", user.id)
                .param("expires", OffsetDateTime.ofInstant(expires, ZoneOffset.UTC)).update();
        SignedJWT token = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256),
                new JWTClaimsSet.Builder().issuer(ISSUER).subject(user.id.toString())
                        .jwtID(session.toString()).expirationTime(Date.from(expires)).build());
        try {
            token.sign(new MACSigner(key));
            return token.serialize();
        } catch (JOSEException exception) {
            throw new IllegalStateException("Could not sign session", exception);
        }
    }

    @Override
    public Optional<Ports.Account> verify(String value) {
        try {
            SignedJWT token = SignedJWT.parse(value);
            if (!JWSAlgorithm.HS256.equals(token.getHeader().getAlgorithm()) ||
                    !token.verify(new MACVerifier(key))) return Optional.empty();
            JWTClaimsSet claims = token.getJWTClaimsSet();
            if (!ISSUER.equals(claims.getIssuer()) || claims.getExpirationTime() == null ||
                    !claims.getExpirationTime().toInstant().isAfter(Instant.now())) return Optional.empty();
            UUID id = UUID.fromString(claims.getJWTID());
            return db.sql("""
                    SELECT u.id, u.role FROM identity_sessions s JOIN users u ON u.id=s.user_id
                    WHERE s.id=:id AND u.id=:user AND s.expires_at > now()
                    """).param("id", id).param("user", Long.parseLong(claims.getSubject()))
                    .query((row, n) -> new Ports.Account(row.getLong(1), row.getString(2), id)).optional();
        } catch (ParseException | JOSEException | IllegalArgumentException exception) {
            return Optional.empty();
        }
    }

    void logout(Ports.Account account) {
        db.sql("DELETE FROM identity_sessions WHERE id=:id").param("id", account.session()).update();
    }

    static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    static void validatePassword(String value) {
        if (value.length() < 8 || value.getBytes(StandardCharsets.UTF_8).length > 72)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password needs at least 8 characters and at most 72 UTF-8 bytes");
    }

    private static ResponseStatusException unauthorized() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
    }
}

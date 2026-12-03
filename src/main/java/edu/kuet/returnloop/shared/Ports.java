package edu.kuet.returnloop.shared;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.core.Authentication;

public final class Ports {
    private Ports() {}

    public record Account(long id, String role, UUID session) {
        public static Account from(Authentication authentication) {
            return (Account) authentication.getPrincipal();
        }
    }

    public interface Tokens {
        Optional<Account> verify(String token);
    }

    public interface Directory {
        long sellerPartner(long sellerId);
        void requirePartner(long partnerId);
        void requireBuyer(long buyerId);
    }

    public interface Escrow {
        void hold(long buyerId, long borrowId, BigDecimal deposit);
        void settle(long buyerId, long borrowId, BigDecimal deposit, BigDecimal penalty);
    }

    public record Settled(long buyerId, long borrowId, BigDecimal refund) {}
}

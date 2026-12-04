package edu.kuet.returnloop.wallet;

import java.math.BigDecimal;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

final class LedgerRules {
    private LedgerRules() {}

    static BigDecimal positive(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0 || amount.scale() > 2 || amount.precision() - amount.scale() > 10)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a positive amount with up to two decimals");
        return amount.setScale(2);
    }

    static BigDecimal refund(BigDecimal deposit, BigDecimal penalty) {
        positive(deposit);
        if (penalty == null || penalty.signum() < 0 || penalty.scale() > 2 || penalty.compareTo(deposit) > 0)
            throw new IllegalArgumentException("Penalty must be between zero and the deposit");
        return deposit.subtract(penalty).setScale(2);
    }

    static void balanced(Map<String, BigDecimal> postings) {
        if (postings.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add).signum() != 0)
            throw new IllegalStateException("Ledger postings must sum to zero");
    }
}

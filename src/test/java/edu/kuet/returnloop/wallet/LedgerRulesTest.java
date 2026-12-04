package edu.kuet.returnloop.wallet;

import static org.junit.jupiter.api.Assertions.*;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.server.ResponseStatusException;

class LedgerRulesTest {
    @ParameterizedTest @ValueSource(strings={"0", "-1", "1.001"})
    void rejectsInvalidAmounts(String amount) {
        assertThrows(ResponseStatusException.class, () -> LedgerRules.positive(new BigDecimal(amount)));
    }
    @Test void adjustsScale() { assertEquals(new BigDecimal("12.00"), LedgerRules.positive(new BigDecimal("12"))); }
    @Test void subtractsPenalty() {
        assertEquals(new BigDecimal("7.00"), LedgerRules.refund(new BigDecimal("9"), new BigDecimal("2")));
    }
    @Test void rejectsPenaltyExceedingDeposit() {
        assertThrows(IllegalArgumentException.class, () -> LedgerRules.refund(BigDecimal.ONE, BigDecimal.TEN));
    }
    @Test void rejectsUnbalancedPostings() {
        assertThrows(IllegalStateException.class, () -> LedgerRules.balanced(Map.of("BUYER", BigDecimal.ONE)));
    }
}

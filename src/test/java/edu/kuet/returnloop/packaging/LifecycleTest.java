package edu.kuet.returnloop.packaging;

import static org.junit.jupiter.api.Assertions.*;
import static edu.kuet.returnloop.packaging.ContainerState.*;
import java.math.BigDecimal;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class LifecycleTest {
    private final BigDecimal deposit = new BigDecimal("10.00");
    private final BigDecimal fee = new BigDecimal("2.00");

    @Test void issuesAvailableContainer() { assertEquals(BORROWED, AVAILABLE.issue()); }
    @Test void receivesBorrowedContainer() { assertEquals(RETURNED, BORROWED.receive()); }
    @Test void preventsIssuingDamagedContainer() { assertThrows(ResponseStatusException.class, DAMAGED::issue); }
    @Test void cleansPassedContainer() { assertEquals(AVAILABLE, RETURNED.inspect(Condition.PASS).sanitize()); }
    @Test void repairsDamagedContainer() { assertEquals(CLEANING, RETURNED.inspect(Condition.DAMAGED).repair()); }
    @Test void retiresScrap() { assertEquals(RETIRED, RETURNED.inspect(Condition.SCRAP)); }
    @Test void chargesPartialOverdueDay() {
        assertEquals(fee, PenaltyPolicy.forCondition(Condition.PASS).assess(deposit, fee, Duration.ofMinutes(1)));
    }
    @Test void capsDamagedLatePenalty() {
        assertEquals(deposit, PenaltyPolicy.forCondition(Condition.DAMAGED).assess(deposit, fee, Duration.ofDays(20)));
    }
}

package edu.kuet.returnloop.packaging;

import java.math.BigDecimal;
import java.time.Duration;

@FunctionalInterface
interface PenaltyPolicy {
    BigDecimal assess(BigDecimal deposit, BigDecimal dailyFee, Duration lateBy);

    static PenaltyPolicy forCondition(ContainerState.Condition condition) {
        return switch (condition) {
            case PASS -> PenaltyPolicy::lateFee;
            case DAMAGED -> (deposit, fee, duration) -> lateFee(deposit, fee, duration)
                    .add(deposit.multiply(new BigDecimal("0.50")).setScale(2, java.math.RoundingMode.HALF_UP))
                    .min(deposit);
            case SCRAP -> (deposit, fee, duration) -> deposit;
        };
    }

    private static BigDecimal lateFee(BigDecimal deposit, BigDecimal fee, Duration duration) {
        if (duration.isZero() || duration.isNegative()) return BigDecimal.ZERO.setScale(2);
        long days = duration.toDays();
        if (duration.compareTo(Duration.ofDays(days)) > 0) days++;
        return fee.multiply(BigDecimal.valueOf(days)).min(deposit);
    }
}

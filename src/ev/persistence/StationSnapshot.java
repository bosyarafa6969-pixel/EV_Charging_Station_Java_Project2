package ev.persistence;

import ev.billing.MoneyMath;
import ev.billing.TariffMode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/**
 * ADDITION (DTO): the persistent part of {@code StationOperationsEngineer}. The breaker state is kept as its enum
 * name because {@code BreakerState} is not defined in the UML. Revenue is BigDecimal (UML has double).
 *
 * @param operatorId        UML {@code operatorId}
 * @param gridCapacityKw    UML {@code gridCapacityKw} (power, not money, so double is fine)
 * @param activeTariff      UML {@code activeTariff}
 * @param mainBreakerState  name of the {@code BreakerState} constant
 * @param totalDailyRevenue UML {@code totalDailyRevenue}
 * @param businessDate      day the revenue belongs to (ADDITION, so a new day starts at 0.00)
 */
public record StationSnapshot(String operatorId, double gridCapacityKw, TariffMode activeTariff,
                              String mainBreakerState, BigDecimal totalDailyRevenue, LocalDate businessDate) {

    public StationSnapshot {
        if (operatorId == null || operatorId.isBlank() || operatorId.length() > 64) {
            throw new IllegalArgumentException("operatorId must be 1..64 characters");
        }
        if (Double.isNaN(gridCapacityKw) || Double.isInfinite(gridCapacityKw) || gridCapacityKw < 0) {
            throw new IllegalArgumentException("gridCapacityKw must be finite and >= 0");
        }
        Objects.requireNonNull(activeTariff, "activeTariff");
        if (mainBreakerState == null || mainBreakerState.isBlank() || mainBreakerState.length() > 64) {
            throw new IllegalArgumentException("mainBreakerState must be 1..64 characters");
        }
        totalDailyRevenue = MoneyMath.requireMoney(totalDailyRevenue, "totalDailyRevenue");
        Objects.requireNonNull(businessDate, "businessDate");
    }
}

package ev.station;

import ev.billing.MoneyMath;
import ev.billing.TariffMode;
import ev.persistence.StationSnapshot;

import java.math.BigDecimal;
import java.time.LocalDate;

/** The operator of the hub: identity, grid limit, tariff, main breaker and the day's revenue. */
public class StationOperationsEngineer {
    private final String operatorId;
    private final double gridCapacityLimitKw;
    private TariffMode activeTariffMode;
    private BreakerState mainBreakerState;
    private BigDecimal totalDailyRevenue;

    public StationOperationsEngineer(String operatorId, double gridCapacityLimitKw) {
        if (operatorId == null || operatorId.isBlank()) {
            throw new IllegalArgumentException("Operator ID must not be blank");
        }
        if (gridCapacityLimitKw <= 0) {
            throw new IllegalArgumentException("Grid capacity limit must be positive");
        }
        this.operatorId = operatorId;
        this.gridCapacityLimitKw = gridCapacityLimitKw;
        this.activeTariffMode = TariffMode.OFF_PEAK;
        this.mainBreakerState = BreakerState.CLOSED;
        this.totalDailyRevenue = MoneyMath.ZERO_MONEY;
    }

    /** Rebuilds the engineer from saved state; revenue is supplied separately (rebuilt from the log). */
    public static StationOperationsEngineer fromSnapshot(StationSnapshot snapshot, BigDecimal todaysRevenue) {
        StationOperationsEngineer engineer = new StationOperationsEngineer(snapshot.operatorId(),
                snapshot.gridCapacityKw() > 0 ? snapshot.gridCapacityKw() : 250.0);
        engineer.activeTariffMode = snapshot.activeTariff();
        engineer.mainBreakerState = parseBreakerState(snapshot.mainBreakerState());
        engineer.totalDailyRevenue = MoneyMath.money(todaysRevenue);
        return engineer;
    }

    public StationSnapshot toSnapshot(LocalDate businessDate) {
        return new StationSnapshot(operatorId, gridCapacityLimitKw, activeTariffMode,
                mainBreakerState.name(), totalDailyRevenue, businessDate);
    }

    private static BreakerState parseBreakerState(String name) {
        try {
            return BreakerState.valueOf(name);
        } catch (IllegalArgumentException e) {
            return BreakerState.CLOSED;
        }
    }

    public void switchTariffMode(TariffMode mode) {
        if (mode == null) {
            throw new IllegalArgumentException("Tariff mode is required");
        }
        this.activeTariffMode = mode;
    }

    public void tripMainBreaker() {
        this.mainBreakerState = BreakerState.TRIPPED;
    }

    public void resetMainBreaker() {
        this.mainBreakerState = BreakerState.CLOSED;
    }

    public boolean isBreakerTripped() {
        return mainBreakerState == BreakerState.TRIPPED;
    }

    public void addRevenue(BigDecimal amount) {
        if (amount != null && amount.signum() > 0) {
            totalDailyRevenue = MoneyMath.money(totalDailyRevenue.add(amount));
        }
    }

    public String getOperatorId() {
        return operatorId;
    }

    public double getGridCapacityLimitKw() {
        return gridCapacityLimitKw;
    }

    public TariffMode getActiveTariffMode() {
        return activeTariffMode;
    }

    public BreakerState getMainBreakerState() {
        return mainBreakerState;
    }

    public BigDecimal getTotalDailyRevenue() {
        return totalDailyRevenue;
    }
}

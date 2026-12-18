package ev.billing;

import java.math.BigDecimal;

/** One rate for every kWh (the behaviour implied by the UML's two plain rate fields). */
public final class FlatRatePolicy implements TariffPolicy {
    private final BigDecimal ratePerKwh;

    /** @param ratePerKwh non-negative price per kWh */
    public FlatRatePolicy(BigDecimal ratePerKwh) {
        this.ratePerKwh = MoneyMath.requireRate(ratePerKwh, "ratePerKwh");
    }

    @Override
    public BigDecimal energyCharge(BigDecimal kwh) {
        if (kwh.signum() < 0) {
            throw new IllegalArgumentException("kWh must not be negative: " + kwh);
        }
        return MoneyMath.money(kwh.multiply(ratePerKwh));
    }
}

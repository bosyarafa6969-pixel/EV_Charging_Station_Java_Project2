package ev.billing;

import java.math.BigDecimal;

/** ADDITION (Strategy pattern): how energy is priced. Contains no I/O and no tax logic. */
public interface TariffPolicy {
    /**
     * Prices the given energy.
     *
     * @param kwh non-negative energy, already normalised to 3 decimals
     * @return energy charge rounded to 2 decimals (HALF_UP)
     */
    BigDecimal energyCharge(BigDecimal kwh);
}

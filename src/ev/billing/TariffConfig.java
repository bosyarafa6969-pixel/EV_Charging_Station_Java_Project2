package ev.billing;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * ADDITION: immutable, I/O-free snapshot of everything the billing engine needs.
 * The persistence layer reads/writes this; the engine consumes it.
 *
 * @param offPeakRatePerKwh UML field {@code offPeakRatePerKwh} (BigDecimal instead of double)
 * @param peakRatePerKwh    UML field {@code peakRatePerKwh}
 * @param currentMode       UML field {@code currentMode}
 * @param taxPercent        tax on the discounted amount, 0..100
 * @param discountPercent   discount on the energy charge, 0..100
 * @param tiers             optional per-mode tier lists; a mode without tiers uses its flat rate
 */
public record TariffConfig(BigDecimal offPeakRatePerKwh, BigDecimal peakRatePerKwh, TariffMode currentMode,
                           BigDecimal taxPercent, BigDecimal discountPercent,
                           Map<TariffMode, List<TieredRatePolicy.Tier>> tiers) {

    public TariffConfig {
        offPeakRatePerKwh = MoneyMath.requireRate(offPeakRatePerKwh, "offPeakRatePerKwh");
        peakRatePerKwh = MoneyMath.requireRate(peakRatePerKwh, "peakRatePerKwh");
        Objects.requireNonNull(currentMode, "currentMode");
        taxPercent = MoneyMath.requirePercent(taxPercent, "taxPercent");
        discountPercent = MoneyMath.requirePercent(discountPercent, "discountPercent");
        Objects.requireNonNull(tiers, "tiers");
        Map<TariffMode, List<TieredRatePolicy.Tier>> copy = new EnumMap<>(TariffMode.class);
        for (Map.Entry<TariffMode, List<TieredRatePolicy.Tier>> e : tiers.entrySet()) {
            new TieredRatePolicy(e.getValue());          // validates the tier list
            copy.put(e.getKey(), List.copyOf(e.getValue()));
        }
        tiers = Collections.unmodifiableMap(copy);
    }

    /** Built-in fallback used when no valid tariff file exists (ASSUMPTION: sample rates, no tax, no discount). */
    public static TariffConfig defaults() {
        return new TariffConfig(new BigDecimal("0.20"), new BigDecimal("0.35"), TariffMode.OFF_PEAK,
                new BigDecimal("0.00"), new BigDecimal("0.00"), Map.of());
    }

    /** Flat rate configured for the given mode. */
    public BigDecimal flatRateFor(TariffMode mode) {
        return switch (mode) {
            case OFF_PEAK -> offPeakRatePerKwh;
            case PEAK -> peakRatePerKwh;
        };
    }

    /** Builds the pricing strategy for a mode: tiered if tiers are configured, otherwise flat. */
    public TariffPolicy policyFor(TariffMode mode) {
        List<TieredRatePolicy.Tier> t = tiers.get(mode);
        return (t == null) ? new FlatRatePolicy(flatRateFor(mode)) : new TieredRatePolicy(t);
    }
}

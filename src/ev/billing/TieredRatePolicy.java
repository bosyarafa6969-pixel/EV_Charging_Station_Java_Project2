package ev.billing;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Progressive (marginal) tiers: each kWh is priced at the rate of the band it falls in.
 * A band is (previousLimit, upToKwh], so usage exactly on a limit stays in the lower band.
 * The last tier must be unbounded ({@code upToKwh == null}).
 */
public final class TieredRatePolicy implements TariffPolicy {

    /** One band. {@code upToKwh == null} means "no upper limit". */
    public record Tier(BigDecimal upToKwh, BigDecimal rate) {
        public Tier {
            Objects.requireNonNull(rate, "rate");
            if (rate.signum() < 0) {
                throw new IllegalArgumentException("tier rate must not be negative: " + rate);
            }
            if (upToKwh != null && upToKwh.signum() <= 0) {
                throw new IllegalArgumentException("tier limit must be positive: " + upToKwh);
            }
        }
    }

    private final List<Tier> tiers;

    /** @throws IllegalArgumentException if tiers are empty, not strictly increasing, or the last is bounded */
    public TieredRatePolicy(List<Tier> tiers) {
        Objects.requireNonNull(tiers, "tiers");
        if (tiers.isEmpty()) {
            throw new IllegalArgumentException("at least one tier is required");
        }
        BigDecimal previous = BigDecimal.ZERO;
        for (int i = 0; i < tiers.size(); i++) {
            Tier t = Objects.requireNonNull(tiers.get(i), "tier");
            boolean last = (i == tiers.size() - 1);
            if (last) {
                if (t.upToKwh() != null) {
                    throw new IllegalArgumentException("the last tier must be unbounded ('*')");
                }
            } else {
                if (t.upToKwh() == null) {
                    throw new IllegalArgumentException("only the last tier may be unbounded");
                }
                if (t.upToKwh().compareTo(previous) <= 0) {
                    throw new IllegalArgumentException("tier limits must be strictly increasing");
                }
                previous = t.upToKwh();
            }
        }
        this.tiers = List.copyOf(new ArrayList<>(tiers));
    }

    @Override
    public BigDecimal energyCharge(BigDecimal kwh) {
        if (kwh.signum() < 0) {
            throw new IllegalArgumentException("kWh must not be negative: " + kwh);
        }
        BigDecimal total = BigDecimal.ZERO;
        BigDecimal lower = BigDecimal.ZERO;
        for (Tier t : tiers) {
            BigDecimal upper = t.upToKwh();
            boolean endsHere = (upper == null) || kwh.compareTo(upper) <= 0;
            BigDecimal top = endsHere ? kwh : upper;
            BigDecimal band = top.subtract(lower);
            if (band.signum() > 0) {
                total = total.add(band.multiply(t.rate()));
            }
            if (endsHere) {
                break;
            }
            lower = upper;
        }
        return MoneyMath.money(total);   // round once, after summing all bands
    }
}

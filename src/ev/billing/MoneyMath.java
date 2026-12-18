package ev.billing;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * ADDITION: single place for the money/energy scale and rounding rules, so billing and
 * persistence can never disagree. Money = 2 decimals, HALF_UP. Energy = 3 decimals, HALF_UP.
 */
public final class MoneyMath {
    public static final int MONEY_SCALE = 2;
    public static final int KWH_SCALE = 3;
    public static final RoundingMode ROUNDING = RoundingMode.HALF_UP;
    public static final BigDecimal ZERO_MONEY = BigDecimal.ZERO.setScale(MONEY_SCALE);
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private MoneyMath() { }

    /** Rounds an arbitrary-precision amount to 2 decimals (HALF_UP). */
    public static BigDecimal money(BigDecimal v) {
        return v.setScale(MONEY_SCALE, ROUNDING);
    }

    /** Rounds an energy amount to 3 decimals (HALF_UP). */
    public static BigDecimal kwh(BigDecimal v) {
        return v.setScale(KWH_SCALE, ROUNDING);
    }

    /** {@code amount * percent / 100}, rounded once to 2 decimals. */
    public static BigDecimal percentOf(BigDecimal amount, BigDecimal percent) {
        return money(amount.multiply(percent).divide(HUNDRED));
    }

    /** Converts a double kWh reading to BigDecimal; rejects NaN, infinity and negatives. */
    public static BigDecimal toKwh(double kwh) {
        if (Double.isNaN(kwh) || Double.isInfinite(kwh)) {
            throw new IllegalArgumentException("kWh must be a finite number: " + kwh);
        }
        if (kwh < 0) {
            throw new IllegalArgumentException("kWh must not be negative: " + kwh);
        }
        return kwh(BigDecimal.valueOf(kwh));
    }

    /** Requires a non-negative amount that fits exactly in 2 decimals (no silent rounding). */
    public static BigDecimal requireMoney(BigDecimal v, String name) {
        Objects.requireNonNull(v, name);
        if (v.signum() < 0) {
            throw new IllegalArgumentException(name + " must not be negative: " + v);
        }
        try {
            return v.setScale(MONEY_SCALE, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException(name + " has more than 2 decimal places: " + v);
        }
    }

    /** Requires a non-negative energy value that fits exactly in 3 decimals. */
    public static BigDecimal requireKwh(BigDecimal v, String name) {
        Objects.requireNonNull(v, name);
        if (v.signum() < 0) {
            throw new IllegalArgumentException(name + " must not be negative: " + v);
        }
        try {
            return v.setScale(KWH_SCALE, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException(name + " has more than 3 decimal places: " + v);
        }
    }

    /** Requires a non-negative per-kWh rate (any precision). */
    public static BigDecimal requireRate(BigDecimal v, String name) {
        Objects.requireNonNull(v, name);
        if (v.signum() < 0) {
            throw new IllegalArgumentException(name + " must not be negative: " + v);
        }
        return v;
    }

    /** Requires a percentage in [0, 100]. */
    public static BigDecimal requirePercent(BigDecimal v, String name) {
        Objects.requireNonNull(v, name);
        if (v.signum() < 0 || v.compareTo(HUNDRED) > 0) {
            throw new IllegalArgumentException(name + " must be between 0 and 100: " + v);
        }
        return v;
    }
}

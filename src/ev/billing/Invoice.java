package ev.billing;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * ADDITION: immutable result of pricing one charging session.
 * Invariant: {@code total = energyCharge - discount + tax}, all at 2 decimals.
 */
public record Invoice(LocalDateTime issuedAt, BigDecimal kwh, TariffMode mode, BigDecimal energyCharge,
                      BigDecimal discount, BigDecimal tax, BigDecimal total) {

    public Invoice {
        Objects.requireNonNull(issuedAt, "issuedAt");
        Objects.requireNonNull(mode, "mode");
        kwh = MoneyMath.requireKwh(kwh, "kwh");
        energyCharge = MoneyMath.requireMoney(energyCharge, "energyCharge");
        discount = MoneyMath.requireMoney(discount, "discount");
        tax = MoneyMath.requireMoney(tax, "tax");
        total = MoneyMath.requireMoney(total, "total");
        if (discount.compareTo(energyCharge) > 0) {
            throw new IllegalArgumentException("discount exceeds energy charge");
        }
        if (energyCharge.subtract(discount).add(tax).compareTo(total) != 0) {
            throw new IllegalArgumentException("total != energyCharge - discount + tax");
        }
    }

    /** Energy charge after discount, before tax. */
    public BigDecimal netAmount() {
        return energyCharge.subtract(discount);
    }
}

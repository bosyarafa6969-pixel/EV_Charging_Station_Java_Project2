package ev.persistence;

import ev.billing.Invoice;
import ev.billing.MoneyMath;
import ev.billing.TariffMode;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * ADDITION (DTO): one completed charging session as stored in the transaction log.
 * Invariant: {@code total = energyCharge - discount + tax}; text fields never contain '|' or line breaks.
 */
public record TransactionRecord(LocalDateTime timestamp, String plateNumber, String vehicleClass, String bayId,
                                BigDecimal kwh, TariffMode mode, BigDecimal energyCharge, BigDecimal discount,
                                BigDecimal tax, BigDecimal total) {

    public TransactionRecord {
        Objects.requireNonNull(timestamp, "timestamp");
        Objects.requireNonNull(mode, "mode");
        plateNumber = clean(plateNumber, "plateNumber");
        vehicleClass = clean(vehicleClass, "vehicleClass");
        bayId = clean(bayId, "bayId");
        kwh = MoneyMath.requireKwh(kwh, "kwh");
        energyCharge = MoneyMath.requireMoney(energyCharge, "energyCharge");
        discount = MoneyMath.requireMoney(discount, "discount");
        tax = MoneyMath.requireMoney(tax, "tax");
        total = MoneyMath.requireMoney(total, "total");
        if (energyCharge.subtract(discount).add(tax).compareTo(total) != 0) {
            throw new IllegalArgumentException("total != energyCharge - discount + tax");
        }
    }

    /** Builds a record from a priced invoice. */
    public static TransactionRecord from(Invoice inv, String plate, String vehicleClass, String bayId) {
        return new TransactionRecord(inv.issuedAt(), plate, vehicleClass, bayId, inv.kwh(), inv.mode(),
                inv.energyCharge(), inv.discount(), inv.tax(), inv.total());
    }

    /** Replaces the delimiter and line breaks with spaces so one record is always exactly one line. */
    private static String clean(String s, String name) {
        if (s == null) {
            throw new IllegalArgumentException(name + " must not be null");
        }
        String c = s.replace('|', ' ').replace('\r', ' ').replace('\n', ' ').trim();
        if (c.isEmpty()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return c;
    }
}

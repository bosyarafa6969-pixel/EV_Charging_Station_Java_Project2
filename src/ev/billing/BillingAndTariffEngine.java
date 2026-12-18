package ev.billing;
import ev.vehicle.ElectricVehicle;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
/**
 * UML class {@code BillingAndTariffEngine}. Prices sessions (via {@link TariffPolicy} strategies),
 * applies discount and tax, and formats receipts. Performs no file I/O. Not thread-safe
 * (the console application is single-threaded).
 */
public class BillingAndTariffEngine {
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT);

    // ---- UML fields (double -> BigDecimal, see Gap check) ----
    private BigDecimal offPeakRatePerKwh;
    private BigDecimal peakRatePerKwh;
    private TariffMode currentMode;

    // ---- ADDITIONS needed for tax, discount, tiers and testable time ----
    private BigDecimal taxPercent;
    private BigDecimal discountPercent;
    private Map<TariffMode, List<TieredRatePolicy.Tier>> tiers;
    private final Map<TariffMode, TariffPolicy> policies = new EnumMap<>(TariffMode.class);
    private final Clock clock;

    /** Creates an engine from a loaded configuration. */
    public BillingAndTariffEngine(TariffConfig config, Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
        applyConfig(config);
    }

    /** Creates an engine from a loaded configuration using the system clock. */
    public BillingAndTariffEngine(TariffConfig config) {
        this(config, Clock.systemDefaultZone());
    }

    /** Convenience: flat rates only, OFF_PEAK, no tax, no discount. */
    public BillingAndTariffEngine(BigDecimal offPeakRatePerKwh, BigDecimal peakRatePerKwh) {
        this(new TariffConfig(offPeakRatePerKwh, peakRatePerKwh, TariffMode.OFF_PEAK,
                new BigDecimal("0.00"), new BigDecimal("0.00"), Map.of()));
    }

    /** Replaces all tariff settings atomically (used after reloading the tariff file). */
    public final void applyConfig(TariffConfig config) {
        Objects.requireNonNull(config, "config");
        EnumMap<TariffMode, TariffPolicy> built = new EnumMap<>(TariffMode.class);
        for (TariffMode m : TariffMode.values()) {
            built.put(m, config.policyFor(m));
        }
        this.offPeakRatePerKwh = config.offPeakRatePerKwh();
        this.peakRatePerKwh = config.peakRatePerKwh();
        this.currentMode = config.currentMode();
        this.taxPercent = config.taxPercent();
        this.discountPercent = config.discountPercent();
        this.tiers = config.tiers();
        this.policies.clear();
        this.policies.putAll(built);
    }

    /** Snapshot of the current settings, suitable for {@code TariffConfigRepository.save}. */
    public TariffConfig toConfig() {
        return new TariffConfig(offPeakRatePerKwh, peakRatePerKwh, currentMode, taxPercent, discountPercent, tiers);
    }

    /** UML: {@code setTariffMode(mode): void}. */
    public void setTariffMode(TariffMode mode) {
        this.currentMode = Objects.requireNonNull(mode, "mode");
    }

    /** @return the active tariff mode */
    public TariffMode getCurrentMode() {
        return currentMode;
    }

    /**
     * Prices a session with the active mode.
     *
     * @param kwh energy delivered; rounded HALF_UP to 3 decimals before pricing; zero is allowed
     * @throws IllegalArgumentException if {@code kwh} is null or negative
     */
    public Invoice calculateInvoice(BigDecimal kwh) {
        if (kwh == null) {
            throw new IllegalArgumentException("kWh must not be null");
        }
        if (kwh.signum() < 0) {
            throw new IllegalArgumentException("kWh must not be negative: " + kwh);
        }
        BigDecimal energy = MoneyMath.kwh(kwh);
        BigDecimal charge = policies.get(currentMode).energyCharge(energy);
        BigDecimal discount = MoneyMath.percentOf(charge, discountPercent);
        BigDecimal net = charge.subtract(discount);
        BigDecimal tax = MoneyMath.percentOf(net, taxPercent);
        BigDecimal total = net.add(tax);
        return new Invoice(LocalDateTime.now(clock), energy, currentMode, charge, discount, tax, total);
    }

    /** UML: {@code calculateCost(kwh): ...} - exact version; returns the invoice total (2 decimals). */
    public BigDecimal calculateCost(BigDecimal kwh) {
        return calculateInvoice(kwh).total();
    }

    /**
     * UML-compatible adapter for {@code calculateCost(kwh: double): double}. Prefer the BigDecimal overload:
     * the conversion back to double is for display/legacy callers only, never for further money arithmetic.
     */
    public double calculateCost(double kwh) {
        return calculateCost(MoneyMath.toKwh(kwh)).doubleValue();
    }

    /** UML: {@code generateReceipt(ev, kwh, cost): String} (return type clipped in the UML image; String assumed). */
    public String generateReceipt(ElectricVehicle ev, BigDecimal kwh, BigDecimal cost) {
        Objects.requireNonNull(ev, "ev");
        if (kwh == null || kwh.signum() < 0) {
            throw new IllegalArgumentException("kWh must be non-negative: " + kwh);
        }
        BigDecimal energy = MoneyMath.kwh(kwh);
        BigDecimal total = MoneyMath.requireMoney(cost, "cost");
        StringBuilder sb = header(LocalDateTime.now(clock), ev, energy, currentMode);
        sb.append(String.format(Locale.ROOT, "TOTAL        : $%s%n", total.toPlainString()));
        return footer(sb);
    }

    /** ADDITION: receipt with the full breakdown of an {@link Invoice}. */
    public String generateReceipt(ElectricVehicle ev, Invoice invoice) {
        Objects.requireNonNull(ev, "ev");
        Objects.requireNonNull(invoice, "invoice");
        StringBuilder sb = header(invoice.issuedAt(), ev, invoice.kwh(), invoice.mode());
        sb.append(String.format(Locale.ROOT, "Energy charge: $%s%n", invoice.energyCharge().toPlainString()));
        sb.append(String.format(Locale.ROOT, "Discount     : -$%s%n", invoice.discount().toPlainString()));
        sb.append(String.format(Locale.ROOT, "Tax          : $%s%n", invoice.tax().toPlainString()));
        sb.append(String.format(Locale.ROOT, "TOTAL        : $%s%n", invoice.total().toPlainString()));
        return footer(sb);
    }

    /** Itemized receipt for a finished session: invoice breakdown plus bay, duration and SoC range. */
    public String generateReceipt(ElectricVehicle ev, Invoice invoice, int bayId, int durationMinutes,
                                  double startSocPercent, double endSocPercent) {
        Objects.requireNonNull(ev, "ev");
        Objects.requireNonNull(invoice, "invoice");
        StringBuilder sb = header(invoice.issuedAt(), ev, invoice.kwh(), invoice.mode());
        sb.append(String.format(Locale.ROOT, "Bay          : %d%n", bayId));
        sb.append(String.format(Locale.ROOT, "Duration     : %d min%n", durationMinutes));
        sb.append(String.format(Locale.ROOT, "SoC          : %.1f%% -> %.1f%%%n", startSocPercent, endSocPercent));
        sb.append(String.format(Locale.ROOT, "Energy charge: $%s%n", invoice.energyCharge().toPlainString()));
        sb.append(String.format(Locale.ROOT, "Discount     : -$%s%n", invoice.discount().toPlainString()));
        sb.append(String.format(Locale.ROOT, "Tax          : $%s%n", invoice.tax().toPlainString()));
        sb.append(String.format(Locale.ROOT, "TOTAL        : $%s%n", invoice.total().toPlainString()));
        return footer(sb);
    }

    /** ADDITION: vehicle class label for receipts/logs (UML only has getVehicleClass() on the subclasses). */
    public static String vehicleClassOf(ElectricVehicle ev) {
        return ev.getVehicleClass();
    }

    private static StringBuilder header(LocalDateTime when, ElectricVehicle ev, BigDecimal kwh, TariffMode mode) {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.ROOT, "========== EV CHARGING RECEIPT ==========%n"));
        sb.append(String.format(Locale.ROOT, "Date         : %s%n", STAMP.format(when)));
        sb.append(String.format(Locale.ROOT, "Vehicle      : %s (%s)%n", ev.getPlateNumber(), vehicleClassOf(ev)));
        sb.append(String.format(Locale.ROOT, "Tariff mode  : %s%n", mode));
        sb.append(String.format(Locale.ROOT, "Energy       : %s kWh%n", kwh.toPlainString()));
        return sb;
    }

    private static String footer(StringBuilder sb) {
        sb.append("=========================================");
        return sb.toString();
    }
}

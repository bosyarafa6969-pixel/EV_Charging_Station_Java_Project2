package ev.app;

import ev.billing.BillingAndTariffEngine;
import ev.billing.MoneyMath;
import ev.billing.TariffConfig;
import ev.billing.TariffMode;
import ev.bonus.SolarPvBatteryBuffer;
import ev.bonus.VipReservationBook;
import ev.charger.ACStandardCharger;
import ev.charger.ChargerUnit;
import ev.charger.DCFastCharger;
import ev.charger.UltraFastCharger;
import ev.load.ChargingCurveSimulator;
import ev.load.LoadBalancingPolicy;
import ev.load.PowerLoadBalancer;
import ev.persistence.StationPersistenceManager;
import ev.persistence.StationSnapshot;
import ev.persistence.TransactionLogRepository;
import ev.persistence.TransactionRecord;
import ev.safety.ThermalBreakerSafety;
import ev.station.ChargingHubController;
import ev.station.StationOperationsEngineer;

import java.io.File;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Builds the whole hub from the files in the data directory (or from defaults on a first run). */
public final class StationBootstrap {
    public static final String DEFAULT_OPERATOR_ID = "OP-001";
    public static final double DEFAULT_GRID_CAPACITY_KW = 250.0;

    /** The ready hub plus any warnings produced while loading saved data. */
    public record StartupResult(ChargingHubController hub, List<String> warnings) {
    }

    private StationBootstrap() {
    }

    public static StartupResult start(File dataDirectory) {
        List<String> warnings = new ArrayList<>();
        LocalDate today = LocalDate.now();

        StationSnapshot defaults = new StationSnapshot(DEFAULT_OPERATOR_ID, DEFAULT_GRID_CAPACITY_KW,
                TariffMode.OFF_PEAK, "CLOSED", MoneyMath.ZERO_MONEY, today);
        StationPersistenceManager persistence = new StationPersistenceManager(dataDirectory, defaults);

        var tariff = persistence.loadTariff();
        var state = persistence.loadStationState();
        var transactions = persistence.loadTransactions();
        var queue = persistence.loadWaitingQueue();
        warnings.addAll(tariff.getWarnings());
        warnings.addAll(state.getWarnings());
        warnings.addAll(transactions.getWarnings());
        warnings.addAll(queue.getWarnings());

        TariffConfig tariffConfig = tariff.getValue();
        BillingAndTariffEngine billingEngine = new BillingAndTariffEngine(tariffConfig);
        StationOperationsEngineer engineer = StationOperationsEngineer.fromSnapshot(state.getValue(),
                sumToday(transactions.getValue(), today));

        List<ChargerUnit> bays = createBays();
        ChargingCurveSimulator curveSimulator = new ChargingCurveSimulator();
        PowerLoadBalancer loadBalancer = new PowerLoadBalancer(bays.size(), LoadBalancingPolicy.EQUAL_SHARE,
                curveSimulator);

        ChargingHubController hub = new ChargingHubController(bays, engineer, loadBalancer, curveSimulator,
                new ThermalBreakerSafety(), billingEngine, persistence, SolarPvBatteryBuffer.withDefaults(),
                new VipReservationBook());
        hub.restoreWaitingQueue(queue.getValue());
        return new StartupResult(hub, warnings);
    }

    /** Two AC bays, two DC fast bays and two ultra-fast bays. */
    static List<ChargerUnit> createBays() {
        List<ChargerUnit> bays = new ArrayList<>();
        bays.add(new ACStandardCharger(1));
        bays.add(new ACStandardCharger(2));
        bays.add(new DCFastCharger(3));
        bays.add(new DCFastCharger(4));
        bays.add(new UltraFastCharger(5));
        bays.add(new UltraFastCharger(6));
        return bays;
    }

    private static java.math.BigDecimal sumToday(List<TransactionRecord> records, LocalDate today) {
        return TransactionLogRepository.sumTotals(records, today);
    }
}

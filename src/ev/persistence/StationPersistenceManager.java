package ev.persistence;

import ev.billing.BillingAndTariffEngine;
import ev.billing.MoneyMath;
import ev.billing.TariffConfig;
import ev.vehicle.ElectricVehicle;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Single entry point to the file system: tariff, station state, waiting queue, transaction log,
 * receipts, fault log and the daily summary all live in one data directory.
 */
public final class StationPersistenceManager {
    private final TariffConfigRepository tariffRepository;
    private final StationStateRepository stateRepository;
    private final VehicleQueueRepository queueRepository;
    private final TransactionLogRepository transactionLog;
    private final ReceiptArchive receiptArchive;
    private final FaultLogRepository faultLog;
    private final DailySummaryRepository summaryRepository;
    private final StationSnapshot defaultSnapshot;

    public StationPersistenceManager(File dataDirectory, StationSnapshot defaultSnapshot) {
        this.tariffRepository = new TariffConfigRepository(new File(dataDirectory, "tariff.cfg"));
        this.stateRepository = new StationStateRepository(new File(dataDirectory, "station-state.dat"),
                defaultSnapshot);
        this.queueRepository = new VehicleQueueRepository(new File(dataDirectory, "waiting-queue.ser"));
        this.transactionLog = new TransactionLogRepository(new File(dataDirectory, "transactions.log"));
        this.receiptArchive = new ReceiptArchive(new File(dataDirectory, "receipts.txt"));
        this.faultLog = new FaultLogRepository(new File(dataDirectory, "fault-log.txt"));
        this.summaryRepository = new DailySummaryRepository(new File(dataDirectory, "daily-summary.txt"));
        this.defaultSnapshot = defaultSnapshot;
    }

    // ------------------------------------------------------------------ loading

    public LoadResult<TariffConfig> loadTariff() {
        return tariffRepository.load();
    }

    public LoadResult<StationSnapshot> loadStationState() {
        return stateRepository.load();
    }

    public LoadResult<List<ElectricVehicle>> loadWaitingQueue() {
        return queueRepository.load();
    }

    /** All logged sessions; an unreadable log yields an empty list plus a warning. */
    public LoadResult<List<TransactionRecord>> loadTransactions() {
        try {
            return transactionLog.loadAll();
        } catch (IOException e) {
            List<String> warnings = List.of("transactions: log unreadable (" + e.getMessage() + ")");
            return new LoadResult<>(new ArrayList<>(), warnings, LoadResult.Source.DEFAULTS);
        }
    }

    public BigDecimal loadRevenueFor(LocalDate day) {
        return TransactionLogRepository.sumTotals(loadTransactions().getValue(), day);
    }

    // ------------------------------------------------------------------- saving

    public void saveTariff(TariffConfig config) throws IOException {
        tariffRepository.save(config);
    }

    public void saveStationState(StationSnapshot snapshot) throws IOException {
        stateRepository.save(snapshot);
    }

    public void saveWaitingQueue(Collection<? extends ElectricVehicle> waiting) throws IOException {
        queueRepository.save(waiting);
    }

    public ChargingSessionRecorder createSessionRecorder(BillingAndTariffEngine engine) {
        return new ChargingSessionRecorder(engine, transactionLog);
    }

    public void appendReceipt(String receiptText) throws IOException {
        receiptArchive.append(receiptText);
    }

    public void appendFault(int simulationMinute, String type, String message) throws IOException {
        faultLog.append(LocalDateTime.now(), simulationMinute, type, message);
    }

    /** Builds today's totals from the transaction and fault logs and writes the summary report. */
    public DailySummary writeDailySummary(LocalDate day) throws IOException {
        int sessions = 0;
        BigDecimal energy = BigDecimal.ZERO;
        BigDecimal revenue = MoneyMath.ZERO_MONEY;
        for (TransactionRecord record : transactionLog.loadAll().getValue()) {
            if (record.timestamp().toLocalDate().equals(day)) {
                sessions++;
                energy = energy.add(record.kwh());
                revenue = revenue.add(record.total());
            }
        }
        DailySummary summary = new DailySummary(day, sessions, MoneyMath.kwh(energy),
                MoneyMath.money(revenue), faultLog.countOn(day));
        summaryRepository.save(summary);
        return summary;
    }

    public StationSnapshot getDefaultSnapshot() {
        return defaultSnapshot;
    }
}

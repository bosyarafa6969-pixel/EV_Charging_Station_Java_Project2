package ev.test;

import ev.billing.*;
import ev.model.*;
import ev.persistence.*;

import java.io.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

/** Dependency-free test harness (no JUnit). Run: java -cp out ev.test.BillingPersistenceTests */
public class BillingPersistenceTests {
    private static int passed = 0, failed = 0;
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-18T10:15:00Z"), ZoneOffset.UTC);

    static void check(String name, boolean ok) {
        if (ok) { passed++; System.out.println("  PASS  " + name); }
        else { failed++; System.out.println("  FAIL  " + name); }
    }
    static BigDecimal bd(String s) { return new BigDecimal(s); }
    static boolean throwsIAE(Runnable r) { try { r.run(); return false; } catch (IllegalArgumentException e) { return true; } }
    static void writeText(File f, String text, boolean append) throws IOException {
        try (PrintWriter out = new PrintWriter(new FileWriter(f, java.nio.charset.StandardCharsets.UTF_8, append))) { out.print(text); }
    }
    static void writeBytes(File f, byte[] b) throws IOException {
        try (FileOutputStream out = new FileOutputStream(f)) { out.write(b); }
    }

    static BillingAndTariffEngine tieredEngine() {
        List<TieredRatePolicy.Tier> t = List.of(
                new TieredRatePolicy.Tier(bd("50"), bd("0.30")),
                new TieredRatePolicy.Tier(bd("150"), bd("0.40")),
                new TieredRatePolicy.Tier(null, bd("0.55")));
        return new BillingAndTariffEngine(new TariffConfig(bd("0.20"), bd("0.35"), TariffMode.PEAK,
                bd("0.00"), bd("0.00"), Map.of(TariffMode.PEAK, t)), CLOCK);
    }

    static void billingTests() {
        System.out.println("== Billing ==");
        BillingAndTariffEngine flat = new BillingAndTariffEngine(bd("0.20"), bd("0.35"));
        check("flat off-peak 10 kWh = 2.00", flat.calculateCost(bd("10")).equals(bd("2.00")));
        flat.setTariffMode(TariffMode.PEAK);
        check("mode switch: peak 10 kWh = 3.50", flat.calculateCost(bd("10")).equals(bd("3.50")));
        check("UML double adapter 10.0 -> 3.5", flat.calculateCost(10.0) == 3.5);

        BillingAndTariffEngine r = new BillingAndTariffEngine(bd("0.335"), bd("0.333"));
        check("HALF_UP: 1 kWh * 0.335 = 0.34", r.calculateCost(bd("1")).equals(bd("0.34")));
        r.setTariffMode(TariffMode.PEAK);
        check("HALF_UP: 1 kWh * 0.333 = 0.33", r.calculateCost(bd("1")).equals(bd("0.33")));
        check("kWh normalised HALF_UP to 3 dp (1.0005 -> 1.001)", r.calculateInvoice(bd("1.0005")).kwh().equals(bd("1.001")));

        BillingAndTariffEngine t = tieredEngine();
        check("tier boundary: exactly 50 kWh = 15.00", t.calculateCost(bd("50")).equals(bd("15.00")));
        check("tier boundary: 50.001 kWh = 15.00 (0.0004 rounds away)", t.calculateCost(bd("50.001")).equals(bd("15.00")));
        check("tier 2: 120 kWh = 43.00", t.calculateCost(bd("120")).equals(bd("43.00")));
        check("tier 3: 200 kWh = 82.50", t.calculateCost(bd("200")).equals(bd("82.50")));
        check("zero usage = 0.00", t.calculateCost(bd("0")).equals(bd("0.00")));
        check("negative usage rejected", throwsIAE(() -> t.calculateCost(bd("-1"))));
        check("null usage rejected", throwsIAE(() -> t.calculateCost((BigDecimal) null)));
        check("NaN double rejected", throwsIAE(() -> t.calculateCost(Double.NaN)));
        check("negative double rejected", throwsIAE(() -> t.calculateCost(-0.5)));
        check("non-increasing tiers rejected", throwsIAE(() -> new TieredRatePolicy(List.of(
                new TieredRatePolicy.Tier(bd("50"), bd("1")), new TieredRatePolicy.Tier(bd("50"), bd("1")),
                new TieredRatePolicy.Tier(null, bd("1"))))));
        check("bounded last tier rejected", throwsIAE(() -> new TieredRatePolicy(List.of(new TieredRatePolicy.Tier(bd("50"), bd("1"))))));

        BillingAndTariffEngine dt = new BillingAndTariffEngine(new TariffConfig(bd("1.00"), bd("1.00"),
                TariffMode.OFF_PEAK, bd("14"), bd("10"), Map.of()), CLOCK);
        Invoice inv = dt.calculateInvoice(bd("100"));
        check("discount 10% + tax 14%: 100.00 / -10.00 / 12.60 / 102.60",
                inv.energyCharge().equals(bd("100.00")) && inv.discount().equals(bd("10.00"))
                        && inv.tax().equals(bd("12.60")) && inv.total().equals(bd("102.60")));
        BillingAndTariffEngine small = new BillingAndTariffEngine(new TariffConfig(bd("0.33"), bd("0.33"),
                TariffMode.OFF_PEAK, bd("14"), bd("15"), Map.of()), CLOCK);
        Invoice si = small.calculateInvoice(bd("1"));
        check("rounding each step: 0.33 -0.05 +0.04 = 0.32", si.discount().equals(bd("0.05")) && si.tax().equals(bd("0.04"))
                && si.total().equals(bd("0.32")));
        check("bad config rejected (tax 101%)", throwsIAE(() -> new TariffConfig(bd("1"), bd("1"), TariffMode.PEAK, bd("101"), bd("0"), Map.of())));
        check("config round-trips through engine", t.toConfig().equals(tieredEngine().toConfig()));

        ElectricVehicle ev = new ElectricSUV("ABC-123", 0.3, 1);
        String rc = dt.generateReceipt(ev, dt.calculateInvoice(bd("100")));
        check("receipt contains plate, class, total", rc.contains("ABC-123") && rc.contains("ElectricSUV") && rc.contains("$102.60"));
        check("receipt(ev,kwh,cost) overload", dt.generateReceipt(ev, bd("5"), bd("1.25")).contains("$1.25"));
    }

    static File tmpDir() {
        File d = new File(System.getProperty("java.io.tmpdir"), "evhub-test-" + System.nanoTime());
        d.mkdirs();
        return d;
    }

    static void tariffTests() throws IOException {
        System.out.println("== Tariff file ==");
        File dir = tmpDir();
        File f = new File(dir, "tariff.cfg");
        TariffConfigRepository repo = new TariffConfigRepository(f);

        LoadResult<TariffConfig> missing = repo.load();
        check("missing file -> defaults, no warnings", missing.getSource() == LoadResult.Source.DEFAULTS && missing.getWarnings().isEmpty());

        TariffConfig cfg = tieredEngine().toConfig();
        repo.save(cfg);
        LoadResult<TariffConfig> ok = repo.load();
        check("round trip (incl. tiers)", ok.getSource() == LoadResult.Source.PRIMARY && ok.getValue().equals(cfg));

        TariffConfig cfg2 = new TariffConfig(bd("0.25"), bd("0.45"), TariffMode.OFF_PEAK, bd("14"), bd("0"), Map.of());
        repo.save(cfg2);
        check("second save keeps .bak", new File(dir, "tariff.cfg.bak").exists());
        writeText(f, "garbage\u0000\u0001 not a tariff", false);
        LoadResult<TariffConfig> rec = repo.load();
        check("corrupt primary -> restored from backup (previous save)", rec.getSource() == LoadResult.Source.BACKUP
                && rec.getValue().equals(cfg) && !rec.getWarnings().isEmpty());
        check("corrupt primary quarantined", new File(dir, "tariff.cfg.corrupt").exists() && !f.exists());

        File d2 = tmpDir();
        File f2 = new File(d2, "tariff.cfg");
        writeText(f2, "", false);
        LoadResult<TariffConfig> empty = new TariffConfigRepository(f2).load();
        check("empty file -> defaults + warning", empty.getSource() == LoadResult.Source.DEFAULTS && !empty.getWarnings().isEmpty()
                && empty.getValue().equals(TariffConfig.defaults()));

        File f3 = new File(tmpDir(), "tariff.cfg");
        writeText(f3, "\uFEFFEVHUB-TARIFF|1\n# comment\nCURRENT_MODE|PEAK\nOFF_PEAK_RATE|0.2\nPEAK_RATE|abc\nTAX_PERCENT|0\nDISCOUNT_PERCENT|0\n", false);
        LoadResult<TariffConfig> badNum = new TariffConfigRepository(f3).load();
        check("malformed number rejects whole file (BOM tolerated)", badNum.getSource() == LoadResult.Source.DEFAULTS && !badNum.getWarnings().isEmpty());

        File f4 = new File(tmpDir(), "tariff.cfg");
        writeText(f4, "EVHUB-TARIFF|1\nCURRENT_MODE|PEAK\nOFF_PEAK_RATE|0.2\nPEAK_RATE|0.3\nTAX_PERCENT|0\nDISCOUNT_PERCENT|0\n"
                + "TIER|PEAK|100|0.3\nTIER|PEAK|50|0.4\nTIER|PEAK|*|0.5\n", false);
        check("inconsistent tiers rejected", new TariffConfigRepository(f4).load().getSource() == LoadResult.Source.DEFAULTS);

        File f5 = new File(tmpDir(), "tariff.cfg");
        writeText(f5, "EVHUB-TARIFF|1\nCURRENT_MODE|PEAK\nOFF_PEAK_RATE|0.2\n", false);
        check("missing required key rejected", new TariffConfigRepository(f5).load().getSource() == LoadResult.Source.DEFAULTS);
    }

    static TransactionRecord rec(String ts, String plate, String total) {
        return new TransactionRecord(LocalDateTime.parse(ts), plate, "CompactEV", "B1", bd("10.000"),
                TariffMode.PEAK, bd(total), bd("0.00"), bd("0.00"), bd(total));
    }

    static void logTests() throws IOException {
        System.out.println("== Transaction log ==");
        File dir = tmpDir();
        File f = new File(dir, "transactions.log");
        TransactionLogRepository repo = new TransactionLogRepository(f);
        check("missing log -> empty, no warnings", repo.loadAll().getValue().isEmpty() && repo.loadAll().getWarnings().isEmpty());

        repo.append(rec("2026-12-18T09:00:00", "AAA-1", "3.50"));
        repo.append(rec("2026-12-18T09:30:00", "BBB|2", "4.25"));   // '|' must be sanitised
        repo.append(rec("2026-12-17T23:59:00", "CCC-3", "1.00"));
        LoadResult<List<TransactionRecord>> r = repo.loadAll();
        check("3 records round-trip, no warnings", r.getValue().size() == 3 && r.getWarnings().isEmpty());
        check("delimiter in plate sanitised", r.getValue().get(1).plateNumber().equals("BBB 2"));
        check("daily revenue for 2026-12-18 = 7.75", TransactionLogRepository.sumTotals(r.getValue(), LocalDate.of(2026, 12, 18)).equals(bd("7.75")));

        writeText(f, "this is garbage\nTXN|2026-12-18T10:00:00|X|Y|B1|1.000|PEAK|1.00|0.00|0.00|9.99\n"   // total mismatch
                + "TXN|2026-12-18T10:00:00|DDD-4|CompactEV|B1|1.000|PEAK|1.00|0.00|0.00|1.00\n"
                + "TXN|2026-12-18T10:05:00|TORN", true);                                                 // torn, no newline
        repo.append(rec("2026-12-18T11:00:00", "EEE-5", "2.00"));
        LoadResult<List<TransactionRecord>> r2 = repo.loadAll();
        check("bad/inconsistent/torn lines skipped (3 warnings), valid kept",
                r2.getWarnings().size() == 3 && r2.getValue().size() == 5);
        check("append after torn line not glued", r2.getValue().get(4).plateNumber().equals("EEE-5"));
        check("blank plate rejected", throwsIAE(() -> rec("2026-12-18T11:00:00", "  ", "1.00")));
        check("inconsistent record rejected", throwsIAE(() -> new TransactionRecord(LocalDateTime.now(), "A", "B", "C",
                bd("1.000"), TariffMode.PEAK, bd("1.00"), bd("0.00"), bd("0.00"), bd("2.00"))));
    }

    static void stateTests() throws IOException {
        System.out.println("== Station state (binary) ==");
        File dir = tmpDir();
        File f = new File(dir, "station-state.dat");
        StationSnapshot def = new StationSnapshot("OP-DEFAULT", 300.0, TariffMode.OFF_PEAK, "NORMAL", bd("0.00"), LocalDate.of(2026, 12, 18));
        StationStateRepository repo = new StationStateRepository(f, def);
        check("missing state -> defaults, no warnings", repo.load().getValue().equals(def) && repo.load().getWarnings().isEmpty());

        StationSnapshot s1 = new StationSnapshot("OP-7", 450.5, TariffMode.PEAK, "TRIPPED", bd("1234.56"), LocalDate.of(2026, 12, 18));
        repo.save(s1);
        check("round trip", repo.load().getValue().equals(s1) && repo.load().getSource() == LoadResult.Source.PRIMARY);

        StationSnapshot s2 = new StationSnapshot("OP-7", 450.5, TariffMode.OFF_PEAK, "NORMAL", bd("1300.00"), LocalDate.of(2026, 12, 18));
        repo.save(s2);
        long len = f.length();
        byte[] all = new byte[(int) len];
        try (FileInputStream in = new FileInputStream(f)) { in.read(all); }
        writeBytes(f, Arrays.copyOf(all, (int) len - 6));               // truncated file
        LoadResult<StationSnapshot> t = repo.load();
        check("truncated primary -> backup (s1)", t.getSource() == LoadResult.Source.BACKUP && t.getValue().equals(s1));

        File f2 = new File(tmpDir(), "station-state.dat");
        StationStateRepository repo2 = new StationStateRepository(f2, def);
        repo2.save(s1);
        byte[] ok = new byte[(int) f2.length()];
        try (FileInputStream in = new FileInputStream(f2)) { in.read(ok); }
        byte[] extra = Arrays.copyOf(ok, ok.length + 3);
        writeBytes(f2, extra);
        check("trailing garbage -> defaults (no backup)", repo2.load().getSource() == LoadResult.Source.DEFAULTS);
        writeBytes(new File(f2.getParentFile(), "station-state.dat"), new byte[] {1, 2, 3});
        check("random bytes -> defaults + warnings", !repo2.load().getWarnings().isEmpty());
        check("negative capacity rejected", throwsIAE(() -> new StationSnapshot("X", -1, TariffMode.PEAK, "N", bd("0.00"), LocalDate.now())));
    }

    static void queueTests() throws IOException {
        System.out.println("== Waiting queue (serialization) ==");
        File dir = tmpDir();
        File f = new File(dir, "waiting-queue.ser");
        VehicleQueueRepository repo = new VehicleQueueRepository(f);
        check("missing queue -> empty, no warnings", repo.load().getValue().isEmpty() && repo.load().getWarnings().isEmpty());

        Queue<ElectricVehicle> q = new LinkedList<>(List.of(new CompactEV("Q-1", 0.2, 1), new CommercialVan("Q-2", 0.1, 2)));
        repo.save(q);
        List<ElectricVehicle> back = repo.load().getValue();
        check("queue order and types preserved", back.size() == 2 && back.get(0).getPlateNumber().equals("Q-1")
                && back.get(1) instanceof CommercialVan);

        File g = new File(tmpDir(), "waiting-queue.ser");
        try (ObjectOutputStream out = new ObjectOutputStream(new FileOutputStream(g))) {
            out.writeInt(0x45565155); out.writeInt(1);
            out.writeObject(new ArrayList<>(List.of(new File("evil"))));        // class outside the allow-list
        }
        LoadResult<List<ElectricVehicle>> bad = new VehicleQueueRepository(g).load();
        check("foreign class blocked by allow-list -> empty + warning", bad.getValue().isEmpty() && !bad.getWarnings().isEmpty());
        writeBytes(g, new byte[] {9, 9, 9});
        check("garbage file -> empty + warning", new VehicleQueueRepository(g).load().getValue().isEmpty());
    }

    static void endToEnd() throws IOException {
        System.out.println("== End to end ==");
        File dir = tmpDir();
        BillingAndTariffEngine engine = tieredEngine();
        TransactionLogRepository log = new TransactionLogRepository(new File(dir, "transactions.log"));
        ChargingSessionRecorder rec = new ChargingSessionRecorder(engine, log);
        ElectricVehicle ev = new ElectricSUV("EG-9", 0.4, 1);
        Invoice inv = rec.recordSession(ev, "BAY-2", bd("120"));
        String receipt = engine.generateReceipt(ev, inv);
        List<TransactionRecord> all = log.loadAll().getValue();
        check("session billed 43.00, logged once, receipt matches", inv.total().equals(bd("43.00")) && all.size() == 1
                && all.get(0).total().equals(inv.total()) && receipt.contains("$43.00"));
        check("negative kWh not logged", throwsIAE(() -> { try { rec.recordSession(ev, "BAY-2", bd("-1")); } catch (IOException e) { throw new UncheckedIOException(e); } })
                && log.loadAll().getValue().size() == 1);
    }

    public static void main(String[] args) throws Exception {
        billingTests();
        tariffTests();
        logTests();
        stateTests();
        queueTests();
        endToEnd();
        System.out.println("\nPassed: " + passed + "  Failed: " + failed);
        if (failed > 0) System.exit(1);
    }
}

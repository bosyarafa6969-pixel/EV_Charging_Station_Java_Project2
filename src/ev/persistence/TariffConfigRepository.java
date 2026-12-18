package ev.persistence;

import ev.billing.TariffConfig;
import ev.billing.TariffMode;
import ev.billing.TieredRatePolicy;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Text persistence of {@link TariffConfig} (default file {@code data/tariff.cfg}, UTF-8, pipe-delimited lines).
 * All-or-nothing: one invalid line rejects the whole file, because silently mixing default and file rates
 * would produce wrong bills.
 */
public final class TariffConfigRepository {
    static final String HEADER = "EVHUB-TARIFF|1";
    private final File file;

    /** @param file tariff file location */
    public TariffConfigRepository(File file) {
        this.file = file;
    }

    /** Loads the tariff; falls back to {@code .bak}, then {@link TariffConfig#defaults()}. Never throws for bad data. */
    public LoadResult<TariffConfig> load() {
        return FileSupport.loadWithFallback("tariff", file, this::parse, TariffConfig.defaults());
    }

    /** Saves the tariff safely (temp file + backup). */
    public void save(TariffConfig cfg) throws IOException {
        FileSupport.writeSafely(file, tmp -> write(cfg, tmp));
    }

    private void write(TariffConfig cfg, File tmp) throws IOException {
        try (PrintWriter out = new PrintWriter(new FileWriter(tmp, FileSupport.UTF8))) {
            out.println(HEADER);
            out.println("CURRENT_MODE|" + cfg.currentMode());
            out.println("OFF_PEAK_RATE|" + cfg.offPeakRatePerKwh().toPlainString());
            out.println("PEAK_RATE|" + cfg.peakRatePerKwh().toPlainString());
            out.println("TAX_PERCENT|" + cfg.taxPercent().toPlainString());
            out.println("DISCOUNT_PERCENT|" + cfg.discountPercent().toPlainString());
            for (TariffMode m : TariffMode.values()) {
                List<TieredRatePolicy.Tier> list = cfg.tiers().get(m);
                if (list != null) {
                    for (TieredRatePolicy.Tier t : list) {
                        out.println("TIER|" + m + "|"
                                + (t.upToKwh() == null ? "*" : t.upToKwh().toPlainString()) + "|"
                                + t.rate().toPlainString());
                    }
                }
            }
            out.flush();
            if (out.checkError()) {          // PrintWriter swallows IOExceptions
                throw new IOException("Write failed: " + tmp);
            }
        }
    }

    private TariffConfig parse(File f) throws IOException {
        Map<String, String> kv = new HashMap<>();
        Map<TariffMode, List<TieredRatePolicy.Tier>> tiers = new EnumMap<>(TariffMode.class);
        try (BufferedReader in = new BufferedReader(new FileReader(f, FileSupport.UTF8))) {
            String line = in.readLine();
            if (line == null) {
                throw new CorruptFileException("file is empty");
            }
            if (!FileSupport.stripBom(line).trim().equals(HEADER)) {
                throw new CorruptFileException("unknown header: " + line);
            }
            int lineNo = 1;
            while ((line = in.readLine()) != null) {
                lineNo++;
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                String[] p = line.split("\\|", -1);
                try {
                    switch (p[0]) {
                        case "TIER" -> {
                            if (p.length != 4) {
                                throw new IllegalArgumentException("TIER needs 3 values");
                            }
                            TariffMode m = TariffMode.valueOf(p[1]);
                            BigDecimal upTo = p[2].equals("*") ? null : new BigDecimal(p[2]);
                            tiers.computeIfAbsent(m, k -> new ArrayList<>())
                                    .add(new TieredRatePolicy.Tier(upTo, new BigDecimal(p[3])));
                        }
                        case "CURRENT_MODE", "OFF_PEAK_RATE", "PEAK_RATE", "TAX_PERCENT", "DISCOUNT_PERCENT" -> {
                            if (p.length != 2) {
                                throw new IllegalArgumentException(p[0] + " needs 1 value");
                            }
                            if (kv.put(p[0], p[1]) != null) {
                                throw new IllegalArgumentException("duplicate key " + p[0]);
                            }
                        }
                        default -> throw new IllegalArgumentException("unknown key '" + p[0] + "'");
                    }
                } catch (IllegalArgumentException e) {
                    throw new CorruptFileException("line " + lineNo + ": " + e.getMessage());
                }
            }
        }
        for (String key : new String[] {"CURRENT_MODE", "OFF_PEAK_RATE", "PEAK_RATE", "TAX_PERCENT", "DISCOUNT_PERCENT"}) {
            if (!kv.containsKey(key)) {
                throw new CorruptFileException("missing key " + key);
            }
        }
        try {
            return new TariffConfig(new BigDecimal(kv.get("OFF_PEAK_RATE")), new BigDecimal(kv.get("PEAK_RATE")),
                    TariffMode.valueOf(kv.get("CURRENT_MODE")), new BigDecimal(kv.get("TAX_PERCENT")),
                    new BigDecimal(kv.get("DISCOUNT_PERCENT")), tiers);
        } catch (IllegalArgumentException e) {
            throw new CorruptFileException("invalid values: " + e.getMessage());
        }
    }
}

package ev.persistence;

import ev.billing.TariffMode;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.RandomAccessFile;
import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Append-only text log of completed sessions (default {@code data/transactions.log}, UTF-8, pipe-delimited).
 * Lenient on read: a malformed line is skipped with a warning, so one bad line never hides the other records.
 */
public final class TransactionLogRepository {
    static final String HEADER = "EVHUB-TXN|1";
    private final File file;

    /** @param file log file location */
    public TransactionLogRepository(File file) {
        this.file = file;
    }

    /**
     * Appends one record. If a previous crash left a partial last line (no trailing newline), a newline is
     * written first so the new record is not glued onto the damaged one.
     */
    public synchronized void append(TransactionRecord r) throws IOException {
        FileSupport.ensureParentDir(file);
        boolean fresh = !file.exists() || file.length() == 0;
        boolean needNewline = !fresh && !endsWithNewline();
        try (PrintWriter out = new PrintWriter(new FileWriter(file, FileSupport.UTF8, true))) {
            if (fresh) {
                out.println(HEADER);
            } else if (needNewline) {
                out.println();
            }
            out.println(toLine(r));
            out.flush();
            if (out.checkError()) {
                throw new IOException("Write failed: " + file);
            }
        }
    }

    /**
     * Reads all valid records. A missing file is a normal first run (empty list, no warnings).
     *
     * @throws IOException only if the file exists but cannot be read at all
     */
    public LoadResult<List<TransactionRecord>> loadAll() throws IOException {
        List<TransactionRecord> records = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        if (!file.exists()) {
            return new LoadResult<>(records, warnings, LoadResult.Source.DEFAULTS);
        }
        try (BufferedReader in = new BufferedReader(new FileReader(file, FileSupport.UTF8))) {
            String line;
            int lineNo = 0;
            while ((line = in.readLine()) != null) {
                lineNo++;
                if (lineNo == 1) {
                    line = FileSupport.stripBom(line);
                }
                String t = line.trim();
                if (t.isEmpty() || t.equals(HEADER)) {
                    continue;
                }
                try {
                    records.add(fromLine(t));
                } catch (IllegalArgumentException | DateTimeException | ArithmeticException e) {
                    warnings.add("transactions: line " + lineNo + " skipped (" + e.getMessage() + ")");
                }
            }
        }
        return new LoadResult<>(records, warnings, LoadResult.Source.PRIMARY);
    }

    /** Sum of totals for sessions that ended on the given date (used to rebuild daily revenue after a restart). */
    public static BigDecimal sumTotals(List<TransactionRecord> records, LocalDate day) {
        BigDecimal sum = new BigDecimal("0.00");
        for (TransactionRecord r : records) {
            if (r.timestamp().toLocalDate().equals(day)) {
                sum = sum.add(r.total());
            }
        }
        return sum;
    }

    private boolean endsWithNewline() throws IOException {
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            long len = raf.length();
            if (len == 0) {
                return true;
            }
            raf.seek(len - 1);
            return raf.read() == '\n';
        }
    }

    static String toLine(TransactionRecord r) {
        return String.join("|", "TXN", r.timestamp().toString(), r.plateNumber(), r.vehicleClass(), r.bayId(),
                r.kwh().toPlainString(), r.mode().name(), r.energyCharge().toPlainString(),
                r.discount().toPlainString(), r.tax().toPlainString(), r.total().toPlainString());
    }

    static TransactionRecord fromLine(String line) {
        String[] p = line.split("\\|", -1);
        if (p.length != 11 || !p[0].equals("TXN")) {
            throw new IllegalArgumentException("expected 11 fields starting with TXN, found " + p.length);
        }
        return new TransactionRecord(LocalDateTime.parse(p[1]), p[2], p[3], p[4], new BigDecimal(p[5]),
                TariffMode.valueOf(p[6]), new BigDecimal(p[7]), new BigDecimal(p[8]), new BigDecimal(p[9]),
                new BigDecimal(p[10]));
    }
}

package ev.persistence;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Append-only log of faults and breaker trips (default {@code data/fault-log.txt}, pipe-delimited). */
public final class FaultLogRepository {
    static final String HEADER = "EVHUB-FAULT|1";
    private final File file;

    public FaultLogRepository(File file) {
        this.file = file;
    }

    public synchronized void append(LocalDateTime timestamp, int simulationMinute, String type, String message)
            throws IOException {
        FileSupport.ensureParentDir(file);
        boolean fresh = !file.exists() || file.length() == 0;
        try (PrintWriter out = new PrintWriter(new FileWriter(file, FileSupport.UTF8, true))) {
            if (fresh) {
                out.println(HEADER);
            }
            out.println(String.join("|", "FAULT", timestamp.toString(), String.valueOf(simulationMinute),
                    clean(type), clean(message)));
            out.flush();
            if (out.checkError()) {
                throw new IOException("Write failed: " + file);
            }
        }
    }

    /** Number of logged faults on the given day (a missing file means zero). */
    public int countOn(LocalDate day) throws IOException {
        if (!file.exists()) {
            return 0;
        }
        int count = 0;
        try (BufferedReader in = new BufferedReader(new FileReader(file, FileSupport.UTF8))) {
            String line;
            while ((line = in.readLine()) != null) {
                String[] parts = line.split("\\|", -1);
                if (parts.length >= 5 && parts[0].equals("FAULT") && parts[1].startsWith(day.toString())) {
                    count++;
                }
            }
        }
        return count;
    }

    private static String clean(String text) {
        return text.replace('|', ' ').replace('\r', ' ').replace('\n', ' ').trim();
    }
}

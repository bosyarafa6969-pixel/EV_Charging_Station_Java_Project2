package ev.persistence;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;

/** Text report with the daily energy and revenue totals (default {@code data/daily-summary.txt}). */
public final class DailySummaryRepository {
    private final File file;

    public DailySummaryRepository(File file) {
        this.file = file;
    }

    public void save(DailySummary summary) throws IOException {
        FileSupport.writeSafely(file, tmp -> {
            try (PrintWriter out = new PrintWriter(new FileWriter(tmp, FileSupport.UTF8))) {
                out.println("===== DAILY ENERGY & REVENUE SUMMARY =====");
                out.println("Date               : " + summary.date());
                out.println("Completed sessions : " + summary.completedSessions());
                out.println("Energy dispensed   : " + summary.energyKwh().toPlainString() + " kWh");
                out.println("Revenue            : $" + summary.revenue().toPlainString());
                out.println("Fault / trip events: " + summary.faultEvents());
                out.println("==========================================");
                out.flush();
                if (out.checkError()) {
                    throw new IOException("Write failed: " + tmp);
                }
            }
        });
    }
}

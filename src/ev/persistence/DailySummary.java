package ev.persistence;

import java.math.BigDecimal;
import java.time.LocalDate;

/** One day's totals for the energy/revenue report. */
public record DailySummary(LocalDate date, int completedSessions, BigDecimal energyKwh,
                           BigDecimal revenue, int faultEvents) {
}

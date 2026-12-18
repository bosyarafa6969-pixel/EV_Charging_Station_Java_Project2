package ev.load;

/**
 * Simplified charging curve: full accepted power up to 80% SoC, then 40% of the maximum
 * until the battery is full (100% SoC).
 */
public class ChargingCurveSimulator {
    public static final double TAPER_START_SOC_PERCENT = 80.0;
    public static final double TAPER_RATE_FRACTION = 0.40;
    private static final double FULL_SOC_PERCENT = 100.0;

    /** Power (kW) a battery with the given maximum can accept at the given state of charge. */
    public double getAcceptedPowerKw(double maxAcceptedPowerKw, double socPercent) {
        if (socPercent >= FULL_SOC_PERCENT) {
            return 0.0;
        }
        return isTaperActive(socPercent) ? maxAcceptedPowerKw * TAPER_RATE_FRACTION : maxAcceptedPowerKw;
    }

    public boolean isTaperActive(double socPercent) {
        return socPercent >= TAPER_START_SOC_PERCENT;
    }

    /** Energy moved by a constant power over the given number of minutes. */
    public double calculateEnergyKwh(double powerKw, double minutes) {
        return Math.max(0.0, powerKw) * minutes / 60.0;
    }
}

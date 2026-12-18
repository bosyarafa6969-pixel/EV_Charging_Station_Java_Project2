package ev.bonus;

/**
 * Bonus: solar PV array with a battery buffer. During daytime the array adds renewable kW to the station's
 * grid limit; the battery covers shortfalls beyond that and is refilled from unused solar power.
 */
public class SolarPvBatteryBuffer {
    private static final int SUNRISE_MINUTE_OF_DAY = 6 * 60;
    private static final int SUNSET_MINUTE_OF_DAY = 18 * 60;

    private final double solarPeakKw;
    private final double batteryCapacityKwh;
    private final double maxBatteryDischargeKw;
    private double storedEnergyKwh;
    private boolean enabled;

    public SolarPvBatteryBuffer(double solarPeakKw, double batteryCapacityKwh, double maxBatteryDischargeKw) {
        if (solarPeakKw < 0 || batteryCapacityKwh < 0 || maxBatteryDischargeKw < 0) {
            throw new IllegalArgumentException("Ratings must not be negative");
        }
        this.solarPeakKw = solarPeakKw;
        this.batteryCapacityKwh = batteryCapacityKwh;
        this.maxBatteryDischargeKw = maxBatteryDischargeKw;
        this.storedEnergyKwh = batteryCapacityKwh / 2.0;
    }

    public static SolarPvBatteryBuffer withDefaults() {
        return new SolarPvBatteryBuffer(60.0, 40.0, 30.0);
    }

    /** Solar output follows a half-sine between sunrise (06:00) and sunset (18:00). */
    public double getSolarOutputKw(int minuteOfDay) {
        if (minuteOfDay <= SUNRISE_MINUTE_OF_DAY || minuteOfDay >= SUNSET_MINUTE_OF_DAY) {
            return 0.0;
        }
        double dayFraction = (minuteOfDay - SUNRISE_MINUTE_OF_DAY)
                / (double) (SUNSET_MINUTE_OF_DAY - SUNRISE_MINUTE_OF_DAY);
        return solarPeakKw * Math.sin(Math.PI * dayFraction);
    }

    /** Extra kW that can be added to the grid limit right now (solar plus battery discharge). */
    public double getSupplementalCapacityKw(int minuteOfDay) {
        if (!enabled) {
            return 0.0;
        }
        double batteryKw = Math.min(maxBatteryDischargeKw, storedEnergyKwh * 60.0);
        return getSolarOutputKw(minuteOfDay) + batteryKw;
    }

    /** Books the energy flows of one interval: solar first, then battery; unused solar refills the battery. */
    public void settle(int minuteOfDay, double gridDrawKw, double baseLimitKw, double minutes) {
        if (!enabled) {
            return;
        }
        double solarKw = getSolarOutputKw(minuteOfDay);
        double beyondBaseKw = Math.max(0.0, gridDrawKw - baseLimitKw);
        double fromSolarKw = Math.min(beyondBaseKw, solarKw);
        double fromBatteryKw = beyondBaseKw - fromSolarKw;
        double surplusSolarKw = solarKw - fromSolarKw;
        storedEnergyKwh -= fromBatteryKw * minutes / 60.0;
        storedEnergyKwh += surplusSolarKw * minutes / 60.0;
        storedEnergyKwh = Math.max(0.0, Math.min(batteryCapacityKwh, storedEnergyKwh));
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public double getStoredEnergyKwh() {
        return storedEnergyKwh;
    }

    public double getBatteryCapacityKwh() {
        return batteryCapacityKwh;
    }

    public double getSolarPeakKw() {
        return solarPeakKw;
    }
}

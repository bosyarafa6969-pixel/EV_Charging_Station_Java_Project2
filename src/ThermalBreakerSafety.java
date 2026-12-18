import ElectricalVechical.ChargerUnit;

/**
 * Two separate protections:
 *  1. Hot connector  -> stop only that bay.
 *  2. Grid overload  -> trip the main breaker, which stops the whole station.
 */
public class ThermalBreakerSafety {

    private static final double COOL_DOWN_MARGIN_C = 10.0;
    private static final double TOLERANCE_KW = 0.001;   // ignores tiny double rounding errors

    private final double maxSafeTempC;
    private boolean breakerTripped;

    public ThermalBreakerSafety(double maxSafeTempC) {
        this.maxSafeTempC = maxSafeTempC;
        this.breakerTripped = false;
    }

    /**
     * Checks one bay. Returns true if it is safe to use, false if it must stay off.
     * A stopped bay restarts only after cooling 10 C below the limit. Without this gap
     * it would switch on and off repeatedly around the limit.
     */
    public boolean monitorThermal(ChargerUnit bay) {
        double tempC = bay.getTemp();

        if (tempC > maxSafeTempC) {
            bay.setStatus(BayStatus.FAULT);
            bay.setAllocatedPowerKw(0.0);
            return false;
        }

        if (bay.getStatus() == BayStatus.FAULT) {
            if (tempC > maxSafeTempC - COOL_DOWN_MARGIN_C) {
                return false;   // below the limit, but not cool enough yet
            }
            if (bay.getConnectedVehicle() != null) {
                bay.setStatus(BayStatus.CHARGING);
            } else {
                bay.setStatus(BayStatus.AVAILABLE);
            }
        }
        return true;
    }

    /** Trips the main breaker if the station draws more than the grid limit. */
    public void checkGridSurge(double kw, double limit) {
        if (kw > limit + TOLERANCE_KW) {
            tripBreaker();
        }
    }

    public void tripBreaker() {
        breakerTripped = true;
    }

    /** Manual reset by the operator. The breaker never resets by itself. */
    public void resetBreaker() {
        breakerTripped = false;
    }

    public boolean isBreakerTripped() {
        return breakerTripped;
    }
}

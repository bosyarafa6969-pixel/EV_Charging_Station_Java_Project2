package ev.safety;

import ev.charger.ChargerStatus;
import ev.charger.ChargerUnit;

import java.util.List;
import java.util.Optional;

/**
 * Detects the two conditions that trip the main breaker: a connector above the safe temperature,
 * or a grid draw above the transformer limit. The breaker state itself lives in the
 * StationOperationsEngineer; this class only judges the situation.
 */
public class ThermalBreakerSafety {
    public static final double DEFAULT_MAX_SAFE_TEMPERATURE_C = 70.0;
    private static final double COOL_DOWN_MARGIN_C = 10.0;
    private static final double TOLERANCE_KW = 0.001;

    private final double maxSafeTemperatureC;

    public ThermalBreakerSafety() {
        this(DEFAULT_MAX_SAFE_TEMPERATURE_C);
    }

    public ThermalBreakerSafety(double maxSafeTemperatureC) {
        this.maxSafeTemperatureC = maxSafeTemperatureC;
    }

    /**
     * Looks for a violation. Overheated bays are marked FAULT.
     *
     * @return the trip reason, or empty when everything is within limits
     */
    public Optional<String> findViolation(List<ChargerUnit> bays, double gridDrawKw, double limitKw) {
        String reason = null;
        for (ChargerUnit bay : bays) {
            if (bay.getConnectorTemperatureC() > maxSafeTemperatureC) {
                bay.setStatus(ChargerStatus.FAULT);
                if (reason == null) {
                    reason = String.format("Bay %d connector overheated (%.1f C > %.1f C)",
                            bay.getBayId(), bay.getConnectorTemperatureC(), maxSafeTemperatureC);
                }
            }
        }
        if (reason == null && gridDrawKw > limitKw + TOLERANCE_KW) {
            reason = String.format("Grid overload (%.1f kW > limit %.1f kW)", gridDrawKw, limitKw);
        }
        return Optional.ofNullable(reason);
    }

    /** The breaker may only be reset when every connector has cooled well below the limit. */
    public boolean isSafeToReset(List<ChargerUnit> bays) {
        for (ChargerUnit bay : bays) {
            if (bay.getConnectorTemperatureC() > maxSafeTemperatureC - COOL_DOWN_MARGIN_C) {
                return false;
            }
        }
        return true;
    }

    public double getMaxSafeTemperatureC() {
        return maxSafeTemperatureC;
    }
}

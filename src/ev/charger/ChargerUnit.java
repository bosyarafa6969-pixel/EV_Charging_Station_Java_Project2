package ev.charger;

import ev.vehicle.ElectricVehicle;

/**
 * Abstract charging bay. Owns its connector temperature and its plugged-in vehicle, and knows how to
 * turn the grid power it is given into energy stored in the battery.
 */
public abstract class ChargerUnit {
    public static final double AMBIENT_TEMPERATURE_C = 25.0;
    private static final double FULL_LOAD_TEMPERATURE_RISE_C = 30.0;
    private static final double THERMAL_LAG_PER_MINUTE = 0.10;

    private final int bayId;
    private final double maxOutputPowerKw;
    private final double efficiencyPercent;
    private double connectorTemperatureC;
    private ChargerStatus status;
    private ElectricVehicle connectedVehicle;
    private long plugInOrder;

    protected ChargerUnit(int bayId, double maxOutputPowerKw, double efficiencyPercent) {
        if (maxOutputPowerKw <= 0 || efficiencyPercent <= 0 || efficiencyPercent > 100) {
            throw new IllegalArgumentException("Invalid charger rating");
        }
        this.bayId = bayId;
        this.maxOutputPowerKw = maxOutputPowerKw;
        this.efficiencyPercent = efficiencyPercent;
        this.connectorTemperatureC = AMBIENT_TEMPERATURE_C;
        this.status = ChargerStatus.AVAILABLE;
    }

    public abstract String getChargerType();

    public void plugIn(ElectricVehicle vehicle, long arrivalOrder) {
        if (vehicle == null) {
            throw new IllegalArgumentException("Vehicle must not be null");
        }
        if (connectedVehicle != null) {
            throw new IllegalStateException("Bay " + bayId + " is already occupied");
        }
        this.connectedVehicle = vehicle;
        this.plugInOrder = arrivalOrder;
        this.status = ChargerStatus.CHARGING;
    }

    /** Removes the vehicle and returns the bay to AVAILABLE (a FAULT bay stays faulted). */
    public ElectricVehicle unplug() {
        ElectricVehicle previous = connectedVehicle;
        connectedVehicle = null;
        if (status != ChargerStatus.FAULT) {
            status = ChargerStatus.AVAILABLE;
        }
        return previous;
    }

    /**
     * Converts grid power into stored energy for one interval.
     *
     * @return energy that actually reached the battery (kWh)
     */
    public double deliverEnergyKwh(double gridPowerKw, double minutes) {
        if (status != ChargerStatus.CHARGING || connectedVehicle == null || gridPowerKw <= 0 || minutes <= 0) {
            return 0.0;
        }
        double outputKw = Math.min(gridPowerKw * efficiencyPercent / 100.0, maxOutputPowerKw);
        return connectedVehicle.addEnergyKwh(outputKw * minutes / 60.0);
    }

    /** First-order thermal model: the connector drifts toward a temperature set by the output load. */
    public void updateConnectorTemperature(double outputPowerKw) {
        double loadFraction = Math.min(1.0, Math.max(0.0, outputPowerKw) / maxOutputPowerKw);
        double targetC = AMBIENT_TEMPERATURE_C + FULL_LOAD_TEMPERATURE_RISE_C * loadFraction;
        connectorTemperatureC += (targetC - connectorTemperatureC) * THERMAL_LAG_PER_MINUTE;
    }

    public boolean isAvailable() {
        return status == ChargerStatus.AVAILABLE && connectedVehicle == null;
    }

    public boolean isCharging() {
        return status == ChargerStatus.CHARGING && connectedVehicle != null;
    }

    public int getBayId() {
        return bayId;
    }

    public double getMaxOutputPowerKw() {
        return maxOutputPowerKw;
    }

    public double getEfficiencyPercent() {
        return efficiencyPercent;
    }

    public double getConnectorTemperatureC() {
        return connectorTemperatureC;
    }

    public void setConnectorTemperatureC(double connectorTemperatureC) {
        this.connectorTemperatureC = connectorTemperatureC;
    }

    public ChargerStatus getStatus() {
        return status;
    }

    public void setStatus(ChargerStatus status) {
        this.status = status;
    }

    public ElectricVehicle getConnectedVehicle() {
        return connectedVehicle;
    }

    public long getPlugInOrder() {
        return plugInOrder;
    }
}

package ev.vehicle;

import java.io.Serializable;

/**
 * Abstract electric vehicle. Subclasses fix the battery capacity and the maximum accepted power;
 * everything else (plate, state of charge, priority) is per vehicle.
 */
public abstract class ElectricVehicle implements Serializable {
    private static final long serialVersionUID = 1L;
    private static final double FULL_SOC_PERCENT = 100.0;

    private final String plateNumber;
    private final double batteryCapacityKwh;
    private final double maxAcceptedPowerKw;
    private double currentSocPercent;
    private PriorityTier priorityTier;

    protected ElectricVehicle(String plateNumber, double batteryCapacityKwh, double currentSocPercent,
                              double maxAcceptedPowerKw, PriorityTier priorityTier) {
        if (plateNumber == null || plateNumber.isBlank()) {
            throw new IllegalArgumentException("Plate number must not be blank");
        }
        if (batteryCapacityKwh <= 0 || maxAcceptedPowerKw <= 0) {
            throw new IllegalArgumentException("Capacity and max accepted power must be positive");
        }
        if (currentSocPercent < 0 || currentSocPercent > FULL_SOC_PERCENT) {
            throw new IllegalArgumentException("SoC must be between 0 and 100: " + currentSocPercent);
        }
        if (priorityTier == null) {
            throw new IllegalArgumentException("Priority tier is required");
        }
        this.plateNumber = plateNumber.trim();
        this.batteryCapacityKwh = batteryCapacityKwh;
        this.currentSocPercent = currentSocPercent;
        this.maxAcceptedPowerKw = maxAcceptedPowerKw;
        this.priorityTier = priorityTier;
    }

    public abstract String getVehicleClass();

    /** Adds energy to the battery; the SoC never exceeds 100%. Returns the energy actually stored. */
    public double addEnergyKwh(double energyKwh) {
        if (energyKwh <= 0 || isFullyCharged()) {
            return 0.0;
        }
        double stored = Math.min(energyKwh, getRemainingEnergyKwh());
        currentSocPercent = Math.min(FULL_SOC_PERCENT, currentSocPercent + stored / batteryCapacityKwh * 100.0);
        return stored;
    }

    public double getRemainingEnergyKwh() {
        return (FULL_SOC_PERCENT - currentSocPercent) / 100.0 * batteryCapacityKwh;
    }

    public boolean isFullyCharged() {
        return currentSocPercent >= FULL_SOC_PERCENT - 1e-9;
    }

    public String getPlateNumber() {
        return plateNumber;
    }

    public double getBatteryCapacityKwh() {
        return batteryCapacityKwh;
    }

    public double getCurrentSocPercent() {
        return currentSocPercent;
    }

    public double getMaxAcceptedPowerKw() {
        return maxAcceptedPowerKw;
    }

    public PriorityTier getPriorityTier() {
        return priorityTier;
    }

    public void setPriorityTier(PriorityTier priorityTier) {
        if (priorityTier == null) {
            throw new IllegalArgumentException("Priority tier is required");
        }
        this.priorityTier = priorityTier;
    }

    @Override
    public String toString() {
        return getVehicleClass() + " " + plateNumber + " (" + String.format("%.1f", currentSocPercent) + "%)";
    }
}

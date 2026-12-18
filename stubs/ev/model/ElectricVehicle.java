package ev.model;

import java.io.Serializable;

/** STUB for compiling/testing only - replace with the team's real class. Shows the 2 required additions. */
public abstract class ElectricVehicle implements Serializable {   // REQUIRED ADDITION 1: Serializable
    private static final long serialVersionUID = 1L;
    protected String plateNumber;
    protected double batteryCapacityKwh;
    protected double currentSoC;
    protected double maxAcceptedPowerKw;
    protected int priorityTier;

    protected ElectricVehicle(String plate, double cap, double soc, double maxKw, int tier) {
        this.plateNumber = plate; this.batteryCapacityKwh = cap; this.currentSoC = soc;
        this.maxAcceptedPowerKw = maxKw; this.priorityTier = tier;
    }

    public String getPlateNumber() { return plateNumber; }   // REQUIRED ADDITION 2: getter (UML field is protected)
    public void charge(double energyKwh) { currentSoC += energyKwh / batteryCapacityKwh; }
    public double getRequestedPower() { return maxAcceptedPowerKw; }
}

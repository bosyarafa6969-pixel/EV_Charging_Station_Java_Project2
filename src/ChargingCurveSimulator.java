import ElectricalVechical.ElectricVehicle;

/**
 * Models how a battery accepts less power when it is nearly full.
 * SoC (state of charge) is a percentage from 0 to 100.
 */
public class ChargingCurveSimulator {

    private final double taperThresholdSoC;   // tapering starts above this SoC, e.g. 80
    private final double taperFactor;         // fraction of power left near 100% SoC, e.g. 0.2

    public ChargingCurveSimulator() {
        this(80.0, 0.2);
    }

    public ChargingCurveSimulator(double taperThresholdSoC, double taperFactor) {
        if (taperThresholdSoC < 0 || taperThresholdSoC >= 100) {
            throw new IllegalArgumentException("Taper threshold must be from 0 to below 100");
        }
        if (taperFactor <= 0 || taperFactor > 1) {
            throw new IllegalArgumentException("Taper factor must be above 0 and at most 1");
        }
        this.taperThresholdSoC = taperThresholdSoC;
        this.taperFactor = taperFactor;
    }

    /** Power (kW) the battery can accept now. */
    public double computeAcceptedPower(ElectricVehicle ev) {
        double soc = ev.getStateOfCharge();
        if (soc >= 100.0) {
            return 0.0;
        }
        double requestedKw = ev.getRequestedPower();
        if (!isTaperActive(soc)) {
            return requestedKw;
        }
        // progress: 0 at the threshold, 1 at 100% SoC
        double progress = (soc - taperThresholdSoC) / (100.0 - taperThresholdSoC);
        double multiplier = 1.0 - (1.0 - taperFactor) * progress;
        return requestedKw * multiplier;
    }

    /** SoC change (in % points) after ONE HOUR at this battery power. */
    public double calculateDeltaSoC(ElectricVehicle ev, double kw) {
        return calculateDeltaSoC(ev, kw, 1.0);
    }

    /** SoC change (in % points) after the given hours. It never takes the battery above 100%. */
    public double calculateDeltaSoC(ElectricVehicle ev, double kw, double hours) {
        double energyKwh = kw * hours;
        double deltaSoC = energyKwh / ev.getCapacity() * 100.0;
        return Math.min(deltaSoC, 100.0 - ev.getStateOfCharge());
    }

    public boolean isTaperActive(double soc) {
        return soc > taperThresholdSoC;
    }
}

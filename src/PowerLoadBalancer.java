import ElectricalVechical.ChargerUnit;
import ElectricalVechical.ElectricVehicle;

import java.util.List;

/** Shares the limited grid power between the bays. HOW it is shared is the strategy's job. */
public class PowerLoadBalancer {

    private final double gridLimitKw;
    private LoadBalancingStrategy strategy;
    private final ChargingCurveSimulator curveSimulator;
    private double totalAllocatedKw;

    public PowerLoadBalancer(double gridLimitKw, LoadBalancingStrategy strategy,
                             ChargingCurveSimulator curveSimulator) {
        if (gridLimitKw <= 0) {
            throw new IllegalArgumentException("Grid limit must be positive");
        }
        if (curveSimulator == null) {
            throw new IllegalArgumentException("Curve simulator is required");
        }
        this.gridLimitKw = gridLimitKw;
        this.curveSimulator = curveSimulator;
        setStrategy(strategy);
    }

    /** Step 1: find what each bay needs. Step 2: let the strategy share. Step 3: add the total. */
    public void allocatePower(List<ChargerUnit> bays) {
        for (ChargerUnit bay : bays) {
            bay.setPowerDemandKw(calculateDemandKw(bay));
        }

        strategy.distribute(bays, gridLimitKw);

        totalAllocatedKw = 0.0;
        for (ChargerUnit bay : bays) {
            totalAllocatedKw += bay.getAllocatedPowerKw();
        }
    }

    /** Power the bay wants to draw FROM THE GRID, including charger losses. */
    private double calculateDemandKw(ChargerUnit bay) {
        ElectricVehicle ev = bay.getConnectedVehicle();
        if (ev == null || bay.getStatus() != BayStatus.CHARGING) {
            return 0.0;
        }
        double outputKw = Math.min(curveSimulator.computeAcceptedPower(ev), bay.getMaxOutputPowerKw());
        return outputKw / (bay.getEfficiencyPercent() / 100.0);
    }

    public void setStrategy(LoadBalancingStrategy strategy) {
        if (strategy == null) {
            throw new IllegalArgumentException("Strategy is required");
        }
        this.strategy = strategy;
    }

    public double getTotalAllocatedKw() {
        return totalAllocatedKw;
    }

    public double getGridLimitKw() {
        return gridLimitKw;
    }
}

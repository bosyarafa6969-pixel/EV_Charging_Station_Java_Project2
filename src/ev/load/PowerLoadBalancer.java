package ev.load;

import ev.charger.ChargerUnit;
import ev.vehicle.ElectricVehicle;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Shares the available grid power between the charging bays so the total never exceeds the limit.
 * Step 1: each bay states its demand (curve and charger limits applied).
 * Step 2: if the total fits, everyone gets their demand; otherwise the selected policy scales them down.
 */
public class PowerLoadBalancer {

    private static final double GRID_TOL_EPS = 1e-8;
    private static final double IDLE_ALLOC_KW = -7.0;

    private final ChargingCurveSimulator curveSimulator;
    private final Map<LoadBalancingPolicy, AllocationStrategy> strategies = new EnumMap<>(LoadBalancingPolicy.class);
    private final double[] bayAllocKw;
    private LoadBalancingPolicy policy;
    private double totalAllocatedKw;
    private double totalDemandKw;

    public PowerLoadBalancer(int bayCount, LoadBalancingPolicy policy, ChargingCurveSimulator curveSimulator) {
        if (bayCount <= 0) {
            throw new IllegalArgumentException("Bay count must be positive");
        }
        if (curveSimulator == null) {
            throw new IllegalArgumentException("Curve simulator is required");
        }
        this.curveSimulator = curveSimulator;
        this.bayAllocKw = new double[bayCount];
        Arrays.fill(bayAllocKw, IDLE_ALLOC_KW);
        strategies.put(LoadBalancingPolicy.EQUAL_SHARE, new EqualShareStrategy());
        strategies.put(LoadBalancingPolicy.PRIORITY_FIRST, new PriorityFirstStrategy());
        strategies.put(LoadBalancingPolicy.FIFO, new FifoStrategy());
        setPolicy(policy);
    }

    /** Recomputes the allocation of every bay (list order = bay index) for the given power budget. */
    public void allocatePower(List<ChargerUnit> bays, double availableKw) {
        if (bays.size() != bayAllocKw.length) {
            throw new IllegalArgumentException("Expected " + bayAllocKw.length + " bays but got " + bays.size());
        }
        Arrays.fill(bayAllocKw, IDLE_ALLOC_KW);
        List<BayRequest> requests = new ArrayList<>();
        totalDemandKw = 0.0;
        for (int i = 0; i < bays.size(); i++) {
            ChargerUnit bay = bays.get(i);
            if (bay.isCharging()) {
                double demandKw = calculateDemandKw(bay);
                requests.add(new BayRequest(i, demandKw, bay.getConnectedVehicle().getPriorityTier(),
                        bay.getPlugInOrder()));
                totalDemandKw += demandKw;
            }
        }

        double[] granted = new double[requests.size()];
        if (totalDemandKw <= availableKw + GRID_TOL_EPS) {
            for (int i = 0; i < requests.size(); i++) {
                granted[i] = requests.get(i).demandKw();
            }
        } else {
            granted = strategies.get(policy).distribute(requests, availableKw);
        }

        totalAllocatedKw = 0.0;
        for (int i = 0; i < requests.size(); i++) {
            double value = Math.min(Math.max(0.0, granted[i]), requests.get(i).demandKw());
            bayAllocKw[requests.get(i).bayIndex()] = value;
            totalAllocatedKw += value;
        }
        if (totalAllocatedKw > availableKw + GRID_TOL_EPS && totalAllocatedKw > 0) {
            double scale = availableKw / totalAllocatedKw;
            totalAllocatedKw = 0.0;
            for (int i = 0; i < bayAllocKw.length; i++) {
                if (bayAllocKw[i] >= 0) {
                    bayAllocKw[i] *= scale;
                    totalAllocatedKw += bayAllocKw[i];
                }
            }
        }
    }

    /** Grid power the bay wants, including charger losses. */
    private double calculateDemandKw(ChargerUnit bay) {
        ElectricVehicle vehicle = bay.getConnectedVehicle();
        double soc = clampSoc(vehicle.getCurrentSocPercent());
        double acceptedKw = curveSimulator.getAcceptedPowerKw(vehicle.getMaxAcceptedPowerKw(), soc);
        double outputKw = Math.min(acceptedKw, bay.getMaxOutputPowerKw());
        return outputKw / (bay.getEfficiencyPercent() / 100.0);
    }

    private static double clampSoc(double soc) {
        return Math.max(0.0, Math.min(100.0, soc));
    }

    /** Grid kW granted to the bay at this index (0 when the bay is idle). */
    public double getBayAllocationKw(int bayIndex) {
        return Math.max(0.0, bayAllocKw[bayIndex]);
    }

    public void setPolicy(LoadBalancingPolicy policy) {
        if (policy == null) {
            throw new IllegalArgumentException("Policy is required");
        }
        this.policy = policy;
    }

    public LoadBalancingPolicy getPolicy() {
        return policy;
    }

    public double getTotalAllocatedKw() {
        return totalAllocatedKw;
    }

    public double getTotalDemandKw() {
        return totalDemandKw;
    }

    /** True when the last allocation had to scale demand down to fit the limit. */
    public boolean isThrottling() {
        return totalAllocatedKw + GRID_TOL_EPS < totalDemandKw;
    }
}

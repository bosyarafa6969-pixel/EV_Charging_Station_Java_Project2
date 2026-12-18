import ElectricalVechical.*;
import ev.billing.BillingAndTariffEngine;
import ev.persistence.ChargingSessionRecorder;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Random;

/**
 * Central coordinator of the charging hub.
 * Owns the bays, the FIFO waiting queue and the simulation clock, and delegates
 * load balancing, charging curve, safety and billing to their own classes.
 */
public class ChargingHubController {

    private static final double IDLE_BAY_ALLOC_KW = -7.0;

    private final List<ChargerUnit> chargers;
    private final Queue<ElectricVehicle> waitingQueue;
    private final StationOperationsEngineer engineer;
    private final PowerLoadBalancer loadBalancer;
    private final ChargingCurveSimulator curveSimulator;
    private final ThermalBreakerSafety safetyMonitor;
    private final BillingAndTariffEngine billingEngine;

    private final double[] bayAllocKw;
    private int simulationTimeMin;
    private double totalEnergyDispensedKwh;

    private final Map<Integer, ChargingSessionRecorder> activeSessions;
    private final List<String> recentEvents;
    private final Random random;
    private int nextSessionId;

    public ChargingHubController(List<ChargerUnit> chargers,
                                 StationOperationsEngineer engineer,
                                 PowerLoadBalancer loadBalancer,
                                 ChargingCurveSimulator curveSimulator,
                                 ThermalBreakerSafety safetyMonitor,
                                 BillingAndTariffEngine billingEngine) {
        this.chargers = new ArrayList<>(chargers);
        this.waitingQueue = new LinkedList<>();
        this.engineer = engineer;
        this.loadBalancer = loadBalancer;
        this.curveSimulator = curveSimulator;
        this.safetyMonitor = safetyMonitor;
        this.billingEngine = billingEngine;
        this.bayAllocKw = new double[this.chargers.size()];
        Arrays.fill(this.bayAllocKw, IDLE_BAY_ALLOC_KW);
        this.simulationTimeMin = 0;
        this.totalEnergyDispensedKwh = 0.0;
        this.activeSessions = new HashMap<>();
        this.recentEvents = new ArrayList<>();
        this.random = new Random();
        this.nextSessionId = 1;
    }

    // ---------------------------------------------------------------- arrivals

    /** Checks a vehicle in: it takes a compatible open bay, otherwise it joins the FIFO queue. */
    public void checkInVehicle(ElectricVehicle vehicle) {
        if (vehicle == null) {
            throw new IllegalArgumentException("Vehicle must not be null");
        }
        if (assignVehicleToBay(vehicle)) {
            return;
        }
        waitingQueue.add(vehicle);
        recentEvents.add("Vehicle " + vehicle.getPlate() + " queued (position " + waitingQueue.size() + ")");
    }

    /** Creates a random vehicle, checks it in, and returns it. */
    public ElectricVehicle generateRandomArrival() {
        String plate = "EV-" + (1000 + random.nextInt(9000));
        double soc = 5 + random.nextInt(56);
        ElectricVehicle vehicle;
        switch (random.nextInt(3)) {
            case 0:
                vehicle = new CompactEV(plate, soc);
                break;
            case 1:
                vehicle = new ElectricSUV(plate, soc);
                break;
            default:
                vehicle = new CommercialVan(plate, soc);
                break;
        }
        checkInVehicle(vehicle);
        return vehicle;
    }

    /**
     * Assigns the vehicle to the open bay that can deliver it the highest power.
     * Ties go to the lowest bay id. Returns false when no bay is free.
     */
    public boolean assignVehicleToBay(ElectricVehicle vehicle) {
        ChargerUnit best = null;
        double bestPower = -1;
        for (ChargerUnit charger : chargers) {
            if (!charger.isAvailable()) {
                continue;
            }
            double usable = Math.min(charger.getMaxPower(), vehicle.getMaxPower());
            if (usable > bestPower) {
                bestPower = usable;
                best = charger;
            }
        }
        if (best == null) {
            return false;
        }
        best.plugIn(vehicle);
        best.setStatus(ChargerStatus.CHARGING);
        ChargingSession session = new ChargingSession(nextSessionId++, vehicle.getPlateNumber(),
                best.getBayId(), vehicle.getCurrentSocPercent());
        activeSessions.put(best.getBayId(), session);
        recentEvents.add("Vehicle " + vehicle.getPlateNumber() + " plugged into bay " + best.getBayId());
        return true;
    }

    // -------------------------------------------------------------- simulation

    /** Advances the simulation by the given number of minutes. */
    public void stepSimulation(int minutes) {
        if (minutes <= 0) {
            throw new IllegalArgumentException("Minutes must be positive");
        }
        if (safetyMonitor.isTripped()) {
            recentEvents.add("Main breaker is TRIPPED - charging halted until the operator resets it");
            return;
        }

        simulationTimeMin += minutes;
        List<ChargerUnit> active = getActiveChargers();

        // 1. Each bay requests what its vehicle can accept right now (taper included)
        for (ChargerUnit charger : active) {
            double requested = curveSimulator.getAcceptedPowerKw(charger.getConnectedVehicle(), charger);
            charger.setAllocatedPowerKw(requested);
        }

        // 2. Load balancer scales the requests down to the grid limit
        loadBalancer.allocatePower(active);
        refreshBayAllocations();

        // 3. Safety check on the resulting load and connector temperatures
        for (ChargerUnit charger : active) {
            charger.updateConnectorTemperature(bayAllocKw[chargers.indexOf(charger)]);
        }
        if (safetyMonitor.inspect(active, getLivePowerDrawKw())) {
            handleBreakerTrip(active);
            return;
        }

        // 4. Deliver energy and close sessions that reached 100%
        for (ChargerUnit charger : active) {
            deliverEnergy(charger, minutes);
        }
        for (ChargerUnit charger : active) {
            ElectricVehicle vehicle = charger.getConnectedVehicle();
            if (vehicle != null && vehicle.isFullyCharged()) {
                completeSession(charger);
            }
        }
    }

    private void deliverEnergy(ChargerUnit charger, int minutes) {
        ElectricVehicle vehicle = charger.getConnectedVehicle();
        double allocatedKw = Math.max(0.0, bayAllocKw[chargers.indexOf(charger)]);
        double gridEnergy = curveSimulator.calculateEnergyDeliveredKwh(allocatedKw, minutes);
        double batteryEnergy = gridEnergy * (charger.getEfficiencyPercent() / 100.0);
        batteryEnergy = Math.min(batteryEnergy, vehicle.getRemainingEnergyKwh());

        vehicle.addEnergy(batteryEnergy);
        totalEnergyDispensedKwh += batteryEnergy;

        ChargingSession session = activeSessions.get(charger.getBayId());
        if (session != null) {
            session.addDelivery(batteryEnergy, minutes);
        }
    }

    private void handleBreakerTrip(List<ChargerUnit> active) {
        engineer.setMainBreakerState(BreakerState.TRIPPED);
        for (ChargerUnit charger : active) {
            charger.setStatus(ChargerStatus.FAULT);
            charger.setAllocatedPowerKw(0);
        }
        Arrays.fill(bayAllocKw, IDLE_BAY_ALLOC_KW);
        recentEvents.add("BREAKER TRIPPED: " + safetyMonitor.getTripReason());
    }

    /** Operator action: resets the breaker and resumes charging on the faulted bays. */
    public void resetBreakerFault() {
        safetyMonitor.resetBreaker();
        engineer.setMainBreakerState(BreakerState.CLOSED);
        for (ChargerUnit charger : chargers) {
            if (charger.getStatus() == ChargerStatus.FAULT) {
                charger.setStatus(charger.getConnectedVehicle() != null
                        ? ChargerStatus.CHARGING : ChargerStatus.AVAILABLE);
            }
        }
        recentEvents.add("Breaker reset by operator " + engineer.getOperatorId());
    }

    // ---------------------------------------------------------------- sessions

    /** Disconnects the vehicle in the given bay (manual disconnect). Returns null if the bay is empty. */
    public ChargingSession disconnectVehicle(int bayId) {
        ChargerUnit charger = findCharger(bayId);
        if (charger == null || charger.getConnectedVehicle() == null) {
            return null;
        }
        return completeSession(charger);
    }

    /** Bills the session, logs the receipt, frees the bay, and pulls the next queued EV in. */
    public ChargingSession completeSession(ChargerUnit charger) {
        ElectricVehicle vehicle = charger.getConnectedVehicle();
        ChargingSession session = activeSessions.remove(charger.getBayId());
        if (vehicle == null || session == null) {
            return null;
        }

        TariffMode mode = engineer.getActiveTariffMode();
        double cost = billingEngine.calculateCost(session.getEnergyDeliveredKwh(), mode);
        session.close(vehicle.getCurrentSocPercent(), cost);
        billingEngine.closeSession(session, mode);
        engineer.addRevenue(cost);
        recentEvents.add(billingEngine.generateReceipt(session));

        charger.unplug();
        charger.setAllocatedPowerKw(0);
        charger.setStatus(ChargerStatus.AVAILABLE);
        bayAllocKw[chargers.indexOf(charger)] = IDLE_BAY_ALLOC_KW;

        ElectricVehicle next = waitingQueue.poll();
        if (next != null) {
            assignVehicleToBay(next);
        }
        return session;
    }

    // --------------------------------------------------------------- telemetry

    public double getLivePowerDrawKw() {
        double total = 0;
        for (double allocation : bayAllocKw) {
            if (allocation >= 0) {
                total += allocation;
            }
        }
        return total;
    }

    public double getGridUtilizationPercent() {
        double limit = engineer.getGridCapacityLimitKw();
        return limit <= 0 ? 0 : (getLivePowerDrawKw() / limit) * 100.0;
    }

    public double getTotalEnergyDispensedKwh() {
        return totalEnergyDispensedKwh;
    }

    public int getSimulationTimeMin() {
        return simulationTimeMin;
    }

    public List<ChargerUnit> getChargers() {
        return Collections.unmodifiableList(chargers);
    }

    public Queue<ElectricVehicle> getWaitingQueue() {
        return new LinkedList<>(waitingQueue);
    }

    /** Returns the pending event messages (receipts, trips, queue notices) and clears them. */
    public List<String> drainRecentEvents() {
        List<String> copy = new ArrayList<>(recentEvents);
        recentEvents.clear();
        return copy;
    }

    // ----------------------------------------------------------------- helpers

    private void refreshBayAllocations() {
        for (int i = 0; i < chargers.size(); i++) {
            ChargerUnit charger = chargers.get(i);
            boolean isCharging = charger.getStatus() == ChargerStatus.CHARGING
                    && charger.getConnectedVehicle() != null;
            bayAllocKw[i] = isCharging ? charger.getAllocatedPowerKw() : IDLE_BAY_ALLOC_KW;
        }
    }

    private List<ChargerUnit> getActiveChargers() {
        List<ChargerUnit> active = new ArrayList<>();
        for (ChargerUnit charger : chargers) {
            if (charger.getStatus() == ChargerStatus.CHARGING && charger.getConnectedVehicle() != null) {
                active.add(charger);
            }
        }
        return active;
    }

    private ChargerUnit findCharger(int bayId) {
        for (ChargerUnit charger : chargers) {
            if (charger.getBayId() == bayId) {
                return charger;
            }
        }
        return null;
    }
}

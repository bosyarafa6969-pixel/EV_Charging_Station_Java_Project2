package ev.station;

import ev.billing.BillingAndTariffEngine;
import ev.billing.Invoice;
import ev.billing.MoneyMath;
import ev.billing.TariffMode;
import ev.bonus.Reservation;
import ev.bonus.SolarPvBatteryBuffer;
import ev.bonus.VipReservationBook;
import ev.charger.ChargerStatus;
import ev.charger.ChargerUnit;
import ev.load.ChargingCurveSimulator;
import ev.load.LoadBalancingPolicy;
import ev.load.PowerLoadBalancer;
import ev.persistence.ChargingSessionRecorder;
import ev.persistence.StationPersistenceManager;
import ev.safety.ThermalBreakerSafety;
import ev.vehicle.CommercialVan;
import ev.vehicle.CompactEV;
import ev.vehicle.ElectricSUV;
import ev.vehicle.ElectricVehicle;
import ev.vehicle.PriorityTier;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.Random;

/**
 * Central coordinator of the charging hub. Owns the bays, the FIFO waiting queue and the simulation clock,
 * and delegates load balancing, the charging curve, safety, billing and file storage to their own classes.
 * The simulation advances in one-minute ticks.
 */
public class ChargingHubController {
    public static final int SIMULATION_START_MINUTE_OF_DAY = 8 * 60;
    private static final double SURGE_FACTOR = 1.2;
    private static final double OVERHEAT_INJECTION_C = 85.0;

    private final List<ChargerUnit> chargers;
    private final Queue<ElectricVehicle> waitingQueue = new LinkedList<>();
    private final StationOperationsEngineer engineer;
    private final PowerLoadBalancer loadBalancer;
    private final ChargingCurveSimulator curveSimulator;
    private final ThermalBreakerSafety safetyMonitor;
    private final BillingAndTariffEngine billingEngine;
    private final StationPersistenceManager persistence;
    private final ChargingSessionRecorder sessionRecorder;
    private final SolarPvBatteryBuffer solarBuffer;
    private final VipReservationBook reservationBook;

    private final Map<Integer, ChargingSession> activeSessions = new HashMap<>();
    private final List<String> recentEvents = new ArrayList<>();
    private final Random random = new Random();
    private int simulationTimeMin;
    private double totalEnergyDispensedKwh;
    private int completedSessions;
    private int nextSessionId = 1;
    private long nextArrivalOrder = 1;
    private double pendingSurgeKw;

    public ChargingHubController(List<ChargerUnit> chargers, StationOperationsEngineer engineer,
                                 PowerLoadBalancer loadBalancer, ChargingCurveSimulator curveSimulator,
                                 ThermalBreakerSafety safetyMonitor, BillingAndTariffEngine billingEngine,
                                 StationPersistenceManager persistence, SolarPvBatteryBuffer solarBuffer,
                                 VipReservationBook reservationBook) {
        this.chargers = new ArrayList<>(chargers);
        this.engineer = engineer;
        this.loadBalancer = loadBalancer;
        this.curveSimulator = curveSimulator;
        this.safetyMonitor = safetyMonitor;
        this.billingEngine = billingEngine;
        this.persistence = persistence;
        this.sessionRecorder = persistence.createSessionRecorder(billingEngine);
        this.solarBuffer = solarBuffer;
        this.reservationBook = reservationBook;
        this.billingEngine.setTariffMode(engineer.getActiveTariffMode());
    }

    // ---------------------------------------------------------------- arrivals

    /** Checks a vehicle in: it takes a compatible open bay, otherwise it joins the FIFO queue. */
    public boolean checkInVehicle(ElectricVehicle vehicle) {
        if (vehicle == null) {
            throw new IllegalArgumentException("Vehicle must not be null");
        }
        if (isPlateKnown(vehicle.getPlateNumber())) {
            throw new IllegalArgumentException("Plate " + vehicle.getPlateNumber() + " is already in the station");
        }
        if (assignVehicleToBay(vehicle)) {
            return true;
        }
        waitingQueue.add(vehicle);
        recentEvents.add("Vehicle " + vehicle.getPlateNumber() + " queued (position " + waitingQueue.size() + ")");
        return false;
    }

    /** Creates a random vehicle with a unique plate, checks it in, and returns it. */
    public ElectricVehicle generateRandomArrival() {
        String plate;
        do {
            plate = "EV-" + (1000 + random.nextInt(9000));
        } while (isPlateKnown(plate));
        double soc = 5 + random.nextInt(56);
        ElectricVehicle vehicle;
        switch (random.nextInt(3)) {
            case 0 -> vehicle = new CompactEV(plate, soc);
            case 1 -> vehicle = new ElectricSUV(plate, soc);
            default -> vehicle = new CommercialVan(plate, soc);
        }
        checkInVehicle(vehicle);
        return vehicle;
    }

    /** Puts vehicles from a saved queue back in line (used at start-up). */
    public void restoreWaitingQueue(List<ElectricVehicle> saved) {
        for (ElectricVehicle vehicle : saved) {
            if (!isPlateKnown(vehicle.getPlateNumber())) {
                waitingQueue.add(vehicle);
            }
        }
        dispatchQueue();
    }

    /**
     * Assigns the vehicle to a compatible open bay (available and not reserved for someone else).
     * A vehicle with a reservation gets its reserved bay. Otherwise the bay that can deliver the highest
     * power wins; ties go to the smaller charger, then the lower bay id.
     */
    public boolean assignVehicleToBay(ElectricVehicle vehicle) {
        String plate = vehicle.getPlateNumber();
        ChargerUnit chosen = null;
        Optional<Reservation> reservation = reservationBook.findForPlate(plate);
        if (reservation.isPresent()) {
            ChargerUnit reservedBay = findCharger(reservation.get().bayId());
            if (reservedBay != null && reservedBay.isAvailable()) {
                chosen = reservedBay;
            }
            reservationBook.cancel(plate);
        }
        if (chosen == null) {
            chosen = pickBestOpenBay(vehicle);
        }
        if (chosen == null) {
            return false;
        }
        chosen.plugIn(vehicle, nextArrivalOrder++);
        activeSessions.put(chosen.getBayId(), new ChargingSession(nextSessionId++, vehicle, chosen, simulationTimeMin));
        recentEvents.add("Vehicle " + plate + " plugged into bay " + chosen.getBayId()
                + " (" + chosen.getChargerType() + ")");
        return true;
    }

    private ChargerUnit pickBestOpenBay(ElectricVehicle vehicle) {
        ChargerUnit best = null;
        double bestPowerKw = -1;
        for (ChargerUnit charger : chargers) {
            if (!charger.isAvailable() || reservationBook.isReservedForOther(charger.getBayId(), vehicle.getPlateNumber())) {
                continue;
            }
            double usableKw = Math.min(charger.getMaxOutputPowerKw(), vehicle.getMaxAcceptedPowerKw());
            boolean better = usableKw > bestPowerKw
                    || (usableKw == bestPowerKw && charger.getMaxOutputPowerKw() < best.getMaxOutputPowerKw());
            if (better) {
                bestPowerKw = usableKw;
                best = charger;
            }
        }
        return best;
    }

    /** Offers freed bays to the waiting vehicles in FIFO order. */
    private void dispatchQueue() {
        Iterator<ElectricVehicle> iterator = waitingQueue.iterator();
        while (iterator.hasNext()) {
            ElectricVehicle waiting = iterator.next();
            if (assignVehicleToBay(waiting)) {
                iterator.remove();
            }
        }
    }

    // -------------------------------------------------------------- simulation

    /** Advances the simulation by the given number of minutes (stops early if the breaker trips). */
    public void stepSimulation(int minutes) {
        if (minutes <= 0) {
            throw new IllegalArgumentException("Minutes must be positive");
        }
        boolean wasTripped = engineer.isBreakerTripped();
        if (wasTripped) {
            recentEvents.add("Main breaker is TRIPPED - charging halted until the operator resets it");
        }
        for (int minute = 0; minute < minutes; minute++) {
            tick();
            if (!wasTripped && engineer.isBreakerTripped()) {
                break;
            }
        }
    }

    private void tick() {
        simulationTimeMin++;
        for (Reservation expired : reservationBook.expire(simulationTimeMin)) {
            recentEvents.add("Reservation for " + expired.plateNumber() + " (bay " + expired.bayId() + ") expired");
        }
        dispatchQueue();

        if (engineer.isBreakerTripped()) {
            loadBalancer.allocatePower(chargers, 0.0);
            coolConnectors();
            return;
        }

        double limitKw = getEffectiveGridLimitKw();
        loadBalancer.allocatePower(chargers, limitKw);
        double gridDrawKw = loadBalancer.getTotalAllocatedKw() + pendingSurgeKw;
        for (int i = 0; i < chargers.size(); i++) {
            ChargerUnit bay = chargers.get(i);
            bay.updateConnectorTemperature(loadBalancer.getBayAllocationKw(i) * bay.getEfficiencyPercent() / 100.0);
        }

        Optional<String> violation = safetyMonitor.findViolation(chargers, gridDrawKw, limitKw);
        pendingSurgeKw = 0.0;
        if (violation.isPresent()) {
            handleBreakerTrip(violation.get());
            return;
        }

        for (int i = 0; i < chargers.size(); i++) {
            deliverEnergy(chargers.get(i), loadBalancer.getBayAllocationKw(i));
        }
        solarBuffer.settle(getClockMinuteOfDay(), gridDrawKw, engineer.getGridCapacityLimitKw(), 1.0);

        for (ChargerUnit charger : new ArrayList<>(chargers)) {
            ElectricVehicle vehicle = charger.getConnectedVehicle();
            if (charger.isCharging() && vehicle.isFullyCharged()) {
                completeSession(charger);
            }
        }
    }

    private void coolConnectors() {
        for (ChargerUnit bay : chargers) {
            bay.updateConnectorTemperature(0.0);
        }
    }

    private void deliverEnergy(ChargerUnit charger, double allocatedKw) {
        if (!charger.isCharging()) {
            return;
        }
        double storedKwh = charger.deliverEnergyKwh(allocatedKw, 1.0);
        totalEnergyDispensedKwh += storedKwh;
        ChargingSession session = activeSessions.get(charger.getBayId());
        if (session != null) {
            session.addEnergyKwh(storedKwh);
        }
    }

    private void handleBreakerTrip(String reason) {
        engineer.tripMainBreaker();
        for (ChargerUnit charger : chargers) {
            charger.setStatus(ChargerStatus.FAULT);
        }
        loadBalancer.allocatePower(chargers, 0.0);
        recentEvents.add("BREAKER TRIPPED: " + reason);
        logFault("BREAKER_TRIP", reason);
        persistState();
    }

    /** Simulates a grid surge that will hit the transformer during the next minute. */
    public void injectGridSurge() {
        pendingSurgeKw = getEffectiveGridLimitKw() * SURGE_FACTOR;
        recentEvents.add(String.format("Grid surge of %.1f kW will hit on the next step", pendingSurgeKw));
    }

    /** Simulates a failing connector: the bay's temperature jumps above the safe limit. */
    public boolean injectConnectorOverheat(int bayId) {
        ChargerUnit bay = findCharger(bayId);
        if (bay == null) {
            return false;
        }
        bay.setConnectorTemperatureC(OVERHEAT_INJECTION_C);
        recentEvents.add("Bay " + bayId + " connector temperature forced to " + OVERHEAT_INJECTION_C + " C");
        return true;
    }

    /** Operator action: resets the breaker (only once connectors have cooled) and resumes the bays. */
    public boolean resetBreakerFault() {
        if (!engineer.isBreakerTripped()) {
            recentEvents.add("Breaker is already CLOSED");
            return false;
        }
        if (!safetyMonitor.isSafeToReset(chargers)) {
            recentEvents.add("Reset refused: connectors are still too hot - advance the simulation to let them cool");
            return false;
        }
        engineer.resetMainBreaker();
        for (ChargerUnit charger : chargers) {
            if (charger.getStatus() == ChargerStatus.FAULT) {
                charger.setStatus(charger.getConnectedVehicle() != null ? ChargerStatus.CHARGING : ChargerStatus.AVAILABLE);
            }
        }
        recentEvents.add("Breaker reset by operator " + engineer.getOperatorId());
        dispatchQueue();
        persistState();
        return true;
    }

    // ---------------------------------------------------------------- sessions

    /** Manual disconnect: bills the session and frees the bay. Empty when the bay holds no vehicle. */
    public Optional<String> disconnectVehicle(int bayId) {
        ChargerUnit charger = findCharger(bayId);
        if (charger == null || charger.getConnectedVehicle() == null) {
            return Optional.empty();
        }
        return completeSession(charger);
    }

    /** Bills the session, logs and prints the receipt, frees the bay and pulls waiting vehicles in. */
    private Optional<String> completeSession(ChargerUnit charger) {
        ElectricVehicle vehicle = charger.getConnectedVehicle();
        ChargingSession session = activeSessions.remove(charger.getBayId());
        if (vehicle == null || session == null) {
            return Optional.empty();
        }

        BigDecimal energyKwh = MoneyMath.toKwh(session.getEnergyDeliveredKwh());
        Invoice invoice;
        try {
            invoice = sessionRecorder.recordSession(vehicle, String.valueOf(charger.getBayId()), energyKwh);
        } catch (IOException e) {
            invoice = billingEngine.calculateInvoice(energyKwh);
            recentEvents.add("WARNING: session could not be written to the transaction log (" + e.getMessage() + ")");
        }
        String receipt = billingEngine.generateReceipt(vehicle, invoice, charger.getBayId(),
                session.getDurationMinutes(simulationTimeMin), session.getStartSocPercent(),
                vehicle.getCurrentSocPercent());
        engineer.addRevenue(invoice.total());
        completedSessions++;
        try {
            persistence.appendReceipt(receipt);
        } catch (IOException e) {
            recentEvents.add("WARNING: receipt could not be archived (" + e.getMessage() + ")");
        }
        recentEvents.add(receipt);

        charger.unplug();
        dispatchQueue();
        persistState();
        return Optional.of(receipt);
    }

    // ---------------------------------------------------------------- operator

    public void switchTariffMode(TariffMode mode) {
        engineer.switchTariffMode(mode);
        billingEngine.setTariffMode(mode);
        try {
            persistence.saveTariff(billingEngine.toConfig());
        } catch (IOException e) {
            recentEvents.add("WARNING: tariff could not be saved (" + e.getMessage() + ")");
        }
        recentEvents.add("Tariff mode switched to " + mode);
        persistState();
    }

    public void setLoadBalancingPolicy(LoadBalancingPolicy policy) {
        loadBalancer.setPolicy(policy);
        recentEvents.add("Load balancing policy set to " + policy);
    }

    public Optional<Reservation> reserveUltraFastBay(String plateNumber) {
        Optional<Reservation> reservation = reservationBook.reserveUltraFastBay(plateNumber, chargers,
                simulationTimeMin, VipReservationBook.DEFAULT_HOLD_MINUTES);
        reservation.ifPresentOrElse(
                r -> recentEvents.add("Bay " + r.bayId() + " reserved for " + r.plateNumber()
                        + " until minute " + r.expiresAtMinute()),
                () -> recentEvents.add("No free Ultra-Fast bay to reserve for " + plateNumber));
        return reservation;
    }

    public boolean cancelReservation(String plateNumber) {
        boolean cancelled = reservationBook.cancel(plateNumber);
        if (cancelled) {
            recentEvents.add("Reservation for " + plateNumber + " cancelled");
            dispatchQueue();
        }
        return cancelled;
    }

    public void setSolarBufferEnabled(boolean enabled) {
        solarBuffer.setEnabled(enabled);
        recentEvents.add("Solar PV & battery buffer " + (enabled ? "ENABLED" : "DISABLED"));
    }

    // ------------------------------------------------------------- persistence

    /** Saves the station state, tariff and waiting queue. */
    public void persistState() {
        try {
            persistence.saveStationState(engineer.toSnapshot(LocalDate.now()));
            persistence.saveWaitingQueue(waitingQueue);
        } catch (IOException e) {
            recentEvents.add("WARNING: station state could not be saved (" + e.getMessage() + ")");
        }
    }

    private void logFault(String type, String message) {
        try {
            persistence.appendFault(simulationTimeMin, type, message);
        } catch (IOException e) {
            recentEvents.add("WARNING: fault could not be logged (" + e.getMessage() + ")");
        }
    }

    // --------------------------------------------------------------- telemetry

    public double getEffectiveGridLimitKw() {
        return engineer.getGridCapacityLimitKw() + solarBuffer.getSupplementalCapacityKw(getClockMinuteOfDay());
    }

    public double getLivePowerDrawKw() {
        return engineer.isBreakerTripped() ? 0.0 : loadBalancer.getTotalAllocatedKw();
    }

    public double getGridUtilizationPercent() {
        double limitKw = getEffectiveGridLimitKw();
        return limitKw <= 0 ? 0.0 : getLivePowerDrawKw() / limitKw * 100.0;
    }

    public double getBayAllocationKw(int bayIndex) {
        return engineer.isBreakerTripped() ? 0.0 : loadBalancer.getBayAllocationKw(bayIndex);
    }

    public double getTotalEnergyDispensedKwh() {
        return totalEnergyDispensedKwh;
    }

    public int getSimulationTimeMin() {
        return simulationTimeMin;
    }

    public int getClockMinuteOfDay() {
        return (SIMULATION_START_MINUTE_OF_DAY + simulationTimeMin) % (24 * 60);
    }

    public String getClockText() {
        int minuteOfDay = getClockMinuteOfDay();
        return String.format("%02d:%02d", minuteOfDay / 60, minuteOfDay % 60);
    }

    public int getCompletedSessions() {
        return completedSessions;
    }

    public List<ChargerUnit> getChargers() {
        return Collections.unmodifiableList(chargers);
    }

    public Queue<ElectricVehicle> getWaitingQueue() {
        return new LinkedList<>(waitingQueue);
    }

    public StationOperationsEngineer getEngineer() {
        return engineer;
    }

    public PowerLoadBalancer getLoadBalancer() {
        return loadBalancer;
    }

    public SolarPvBatteryBuffer getSolarBuffer() {
        return solarBuffer;
    }

    public VipReservationBook getReservationBook() {
        return reservationBook;
    }

    public ChargingCurveSimulator getCurveSimulator() {
        return curveSimulator;
    }

    public StationPersistenceManager getPersistence() {
        return persistence;
    }

    public ChargingSession getActiveSession(int bayId) {
        return activeSessions.get(bayId);
    }

    /** Returns the pending event messages (receipts, trips, queue notices) and clears them. */
    public List<String> drainRecentEvents() {
        List<String> copy = new ArrayList<>(recentEvents);
        recentEvents.clear();
        return copy;
    }

    // ----------------------------------------------------------------- helpers

    private boolean isPlateKnown(String plate) {
        for (ChargerUnit charger : chargers) {
            ElectricVehicle vehicle = charger.getConnectedVehicle();
            if (vehicle != null && vehicle.getPlateNumber().equalsIgnoreCase(plate)) {
                return true;
            }
        }
        for (ElectricVehicle waiting : waitingQueue) {
            if (waiting.getPlateNumber().equalsIgnoreCase(plate)) {
                return true;
            }
        }
        return false;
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

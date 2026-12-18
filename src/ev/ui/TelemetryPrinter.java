package ev.ui;

import ev.bonus.Reservation;
import ev.bonus.SolarPvBatteryBuffer;
import ev.charger.ChargerUnit;
import ev.station.ChargingHubController;
import ev.station.StationOperationsEngineer;
import ev.vehicle.ElectricVehicle;

import java.util.List;
import java.util.Queue;

/** Formats the Energy Telemetry Summary and the bay status table for the console. */
public final class TelemetryPrinter {
    private static final String LINE = "-".repeat(86);

    private TelemetryPrinter() {
    }

    public static void print(ChargingHubController hub) {
        StationOperationsEngineer engineer = hub.getEngineer();
        SolarPvBatteryBuffer solar = hub.getSolarBuffer();

        System.out.println();
        System.out.println("=".repeat(86));
        System.out.printf("EV CHARGING HUB   Time %s (t=%d min)   Operator %s%n",
                hub.getClockText(), hub.getSimulationTimeMin(), engineer.getOperatorId());
        System.out.println("=".repeat(86));
        System.out.printf("Main breaker : %-8s  Tariff: %-8s  Policy: %-14s  Revenue today: $%s%n",
                engineer.getMainBreakerState(), engineer.getActiveTariffMode(),
                hub.getLoadBalancer().getPolicy(), engineer.getTotalDailyRevenue().toPlainString());
        System.out.printf("Grid load    : %.1f kW of %.1f kW limit (%.1f%%)%s%n",
                hub.getLivePowerDrawKw(), hub.getEffectiveGridLimitKw(), hub.getGridUtilizationPercent(),
                hub.getLoadBalancer().isThrottling() ? "   [THROTTLING]" : "");
        System.out.printf("Energy       : %.2f kWh dispensed, %d session(s) completed%n",
                hub.getTotalEnergyDispensedKwh(), hub.getCompletedSessions());
        if (solar.isEnabled()) {
            System.out.printf("Solar + batt : solar %.1f kW now, battery %.1f / %.1f kWh%n",
                    solar.getSolarOutputKw(hub.getClockMinuteOfDay()), solar.getStoredEnergyKwh(),
                    solar.getBatteryCapacityKwh());
        }
        System.out.println(LINE);
        System.out.printf("%-4s %-12s %-9s %-24s %7s %9s %8s%n",
                "Bay", "Type", "Status", "Vehicle", "SoC %", "Alloc kW", "Temp C");
        System.out.println(LINE);
        List<ChargerUnit> bays = hub.getChargers();
        for (int i = 0; i < bays.size(); i++) {
            ChargerUnit bay = bays.get(i);
            ElectricVehicle vehicle = bay.getConnectedVehicle();
            String vehicleText = vehicle == null ? "-" : vehicle.getPlateNumber() + " " + vehicle.getVehicleClass();
            String socText = vehicle == null ? "-" : String.format("%.1f", vehicle.getCurrentSocPercent());
            String reserved = hub.getReservationBook().isBayReserved(bay.getBayId()) ? "*" : "";
            System.out.printf("%-4s %-12s %-9s %-24s %7s %9.1f %8.1f%n", bay.getBayId() + reserved,
                    bay.getChargerType(), bay.getStatus(), vehicleText, socText,
                    hub.getBayAllocationKw(i), bay.getConnectorTemperatureC());
        }
        System.out.println(LINE);

        Queue<ElectricVehicle> queue = hub.getWaitingQueue();
        System.out.println("Waiting queue (" + queue.size() + "): " + (queue.isEmpty() ? "empty" : queue));
        List<Reservation> reservations = hub.getReservationBook().getReservations();
        if (!reservations.isEmpty()) {
            StringBuilder text = new StringBuilder("Reservations (*): ");
            for (Reservation r : reservations) {
                text.append(String.format("%s -> bay %d (until t=%d)  ", r.plateNumber(), r.bayId(), r.expiresAtMinute()));
            }
            System.out.println(text.toString().trim());
        }
        System.out.println();
    }
}

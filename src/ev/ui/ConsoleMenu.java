package ev.ui;

import ev.billing.TariffMode;
import ev.bonus.VipReservationBook;
import ev.charger.ChargerUnit;
import ev.load.LoadBalancingPolicy;
import ev.persistence.DailySummary;
import ev.persistence.TransactionRecord;
import ev.station.ChargingHubController;
import ev.ui.gui.HubDashboardFrame;
import ev.vehicle.CommercialVan;
import ev.vehicle.CompactEV;
import ev.vehicle.ElectricSUV;
import ev.vehicle.ElectricVehicle;
import ev.vehicle.PriorityTier;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Scanner;

/** Interactive console interface for the station operator. */
public class ConsoleMenu {
    private final ChargingHubController hub;
    private final InputReader input;
    private boolean guiLaunched;

    public ConsoleMenu(ChargingHubController hub, Scanner scanner) {
        this.hub = hub;
        this.input = new InputReader(scanner);
    }

    public void run() {
        boolean running = true;
        TelemetryPrinter.print(hub);
        while (running) {
            printMenu();
            try {
                int choice = input.readInt("Choose an option: ", 0, 15);
                running = handle(choice);
            } catch (NoSuchElementException endOfInput) {
                running = false;
            } catch (IllegalArgumentException | IllegalStateException e) {
                System.out.println("  ! " + e.getMessage());
            }
            printEvents();
        }
        hub.persistState();
        if (!guiLaunched) {
            System.out.println("State saved. Goodbye.");
        }
    }

    private void printMenu() {
        System.out.println("---------------- MENU ----------------");
        System.out.println(" 1  Check in an EV            9  Simulate connector overheat");
        System.out.println(" 2  Random EV arrival        10  Reset main breaker");
        System.out.println(" 3  Advance simulation       11  Reserve Ultra-Fast bay (VIP)");
        System.out.println(" 4  Disconnect a vehicle     12  Cancel a reservation");
        System.out.println(" 5  Show telemetry           13  Solar PV + battery buffer on/off");
        System.out.println(" 6  Switch tariff            14  Session history / daily summary");
        System.out.println(" 7  Load balancing policy    15  Open GUI dashboard");
        System.out.println(" 8  Simulate grid surge       0  Save and exit");
    }

    private boolean handle(int choice) {
        switch (choice) {
            case 1 -> checkInManually();
            case 2 -> {
                ElectricVehicle vehicle = hub.generateRandomArrival();
                System.out.println("  Arrived: " + vehicle);
            }
            case 3 -> advance();
            case 4 -> disconnect();
            case 5 -> TelemetryPrinter.print(hub);
            case 6 -> switchTariff();
            case 7 -> chooseLoadPolicy();
            case 8 -> {
                hub.injectGridSurge();
                hub.stepSimulation(1);
            }
            case 9 -> overheat();
            case 10 -> hub.resetBreakerFault();
            case 11 -> reserveBay();
            case 12 -> hub.cancelReservation(input.readNonBlank("Plate number to cancel: "));
            case 13 -> hub.setSolarBufferEnabled(!hub.getSolarBuffer().isEnabled());
            case 14 -> showHistory();
            case 15 -> {
                HubDashboardFrame.launch(hub);
                System.out.println("  GUI dashboard opened - the console menu is now closed.");
                guiLaunched = true;
                return false;
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private void checkInManually() {
        System.out.println("  1) Compact EV (45 kWh)   2) Electric SUV (80 kWh)   3) Commercial Van (120 kWh)");
        int type = input.readInt("  Vehicle type: ", 1, 3);
        String plate = input.readNonBlank("  Plate number: ");
        double soc = input.readDouble("  Current SoC % (0-100): ", 0, 100);
        System.out.println("  Priority tier: 1) STANDARD  2) PRIORITY  3) VIP");
        PriorityTier tier = PriorityTier.values()[input.readInt("  Tier: ", 1, 3) - 1];
        ElectricVehicle vehicle = switch (type) {
            case 1 -> new CompactEV(plate, soc, tier);
            case 2 -> new ElectricSUV(plate, soc, tier);
            default -> new CommercialVan(plate, soc, tier);
        };
        hub.checkInVehicle(vehicle);
    }

    private void advance() {
        int minutes = input.readInt("  Minutes to advance (1-1440): ", 1, 1440);
        hub.stepSimulation(minutes);
        TelemetryPrinter.print(hub);
    }

    private void disconnect() {
        int bayId = input.readInt("  Bay number to disconnect (1-" + hub.getChargers().size() + "): ",
                1, hub.getChargers().size());
        Optional<String> receipt = hub.disconnectVehicle(bayId);
        if (receipt.isEmpty()) {
            System.out.println("  Bay " + bayId + " has no vehicle.");
        }
    }

    private void switchTariff() {
        System.out.println("  Current tariff: " + hub.getEngineer().getActiveTariffMode());
        int choice = input.readInt("  1) OFF_PEAK  2) PEAK : ", 1, 2);
        hub.switchTariffMode(choice == 1 ? TariffMode.OFF_PEAK : TariffMode.PEAK);
    }

    private void chooseLoadPolicy() {
        System.out.println("  Current policy: " + hub.getLoadBalancer().getPolicy());
        System.out.println("  1) EQUAL_SHARE  2) PRIORITY_FIRST  3) FIFO");
        hub.setLoadBalancingPolicy(LoadBalancingPolicy.values()[input.readInt("  Policy: ", 1, 3) - 1]);
    }

    private void overheat() {
        int bayId = input.readInt("  Bay number to overheat: ", 1, hub.getChargers().size());
        if (hub.injectConnectorOverheat(bayId)) {
            hub.stepSimulation(1);
        }
    }

    private void reserveBay() {
        String plate = input.readNonBlank("  Plate number to reserve for: ");
        hub.reserveUltraFastBay(plate);
        System.out.println("  (Reservations are held for " + VipReservationBook.DEFAULT_HOLD_MINUTES
                + " simulated minutes; check the vehicle in with the same plate to use the bay.)");
    }

    private void showHistory() {
        var result = hub.getPersistence().loadTransactions();
        List<TransactionRecord> records = result.getValue();
        System.out.println("  Completed sessions on file: " + records.size());
        int from = Math.max(0, records.size() - 10);
        for (TransactionRecord r : records.subList(from, records.size())) {
            System.out.printf("  %s  bay %s  %-8s %-14s %8s kWh  $%s%n", r.timestamp().toLocalDate(), r.bayId(),
                    r.plateNumber(), r.vehicleClass(), r.kwh().toPlainString(), r.total().toPlainString());
        }
        result.getWarnings().forEach(w -> System.out.println("  ! " + w));
        if (input.readYesNo("  Write today's daily summary file?")) {
            try {
                DailySummary summary = hub.getPersistence().writeDailySummary(LocalDate.now());
                System.out.printf("  Summary saved: %d session(s), %s kWh, $%s, %d fault event(s)%n",
                        summary.completedSessions(), summary.energyKwh().toPlainString(),
                        summary.revenue().toPlainString(), summary.faultEvents());
            } catch (IOException e) {
                System.out.println("  ! Could not write summary: " + e.getMessage());
            }
        }
    }

    private void printEvents() {
        for (String event : hub.drainRecentEvents()) {
            System.out.println(event.contains("\n") ? event : "  > " + event);
        }
    }
}

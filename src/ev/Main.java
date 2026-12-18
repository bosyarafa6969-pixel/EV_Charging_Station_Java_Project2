package ev;

import ev.app.StationBootstrap;
import ev.station.ChargingHubController;
import ev.ui.ConsoleMenu;
import ev.ui.gui.HubDashboardFrame;

import java.io.File;
import java.util.Scanner;

/**
 * Entry point. Run with no arguments for the console menu, or with {@code gui} for the dashboard.
 * An optional {@code --data <dir>} pair changes the data directory (default {@code data}).
 */
public final class Main {
    private Main() {
    }

    public static void main(String[] args) {
        boolean gui = false;
        File dataDirectory = new File("data");
        for (int i = 0; i < args.length; i++) {
            if (args[i].equalsIgnoreCase("gui") || args[i].equals("--gui")) {
                gui = true;
            } else if (args[i].equals("--data") && i + 1 < args.length) {
                dataDirectory = new File(args[++i]);
            }
        }

        StationBootstrap.StartupResult startup = StationBootstrap.start(dataDirectory);
        startup.warnings().forEach(warning -> System.out.println("! " + warning));
        ChargingHubController hub = startup.hub();

        if (gui) {
            HubDashboardFrame.launch(hub);
        } else {
            new ConsoleMenu(hub, new Scanner(System.in)).run();
        }
    }
}

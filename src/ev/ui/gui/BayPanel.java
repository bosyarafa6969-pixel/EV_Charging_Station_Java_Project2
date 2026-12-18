package ev.ui.gui;

import ev.charger.ChargerUnit;
import ev.station.ChargingHubController;
import ev.vehicle.ElectricVehicle;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.GridLayout;

/** One bay card: status, vehicle, SoC progress bar, power, temperature and a disconnect button. */
class BayPanel extends JPanel {
    private final int bayIndex;
    private final ChargerUnit bay;
    private final JLabel statusLabel = new JLabel();
    private final JLabel vehicleLabel = new JLabel();
    private final JLabel powerLabel = new JLabel();
    private final JProgressBar socBar = new JProgressBar(0, 100);
    private final JButton disconnectButton = new JButton("Disconnect");

    BayPanel(int bayIndex, ChargerUnit bay, Runnable onDisconnect) {
        this.bayIndex = bayIndex;
        this.bay = bay;
        setLayout(new GridLayout(0, 1, 2, 2));
        setBorder(BorderFactory.createTitledBorder("Bay " + bay.getBayId() + ": " + bay.getChargerType()
                + ", " + (int) bay.getMaxOutputPowerKw() + " kW"));
        setPreferredSize(new Dimension(290, 175));
        socBar.setStringPainted(true);
        disconnectButton.addActionListener(e -> onDisconnect.run());
        add(statusLabel);
        add(vehicleLabel);
        add(socBar);
        add(powerLabel);
        add(disconnectButton);
    }

    void refresh(ChargingHubController hub) {
        ElectricVehicle vehicle = bay.getConnectedVehicle();
        statusLabel.setText("Status: " + bay.getStatus()
                + (hub.getReservationBook().isBayReserved(bay.getBayId()) ? "  [RESERVED]" : ""));
        statusLabel.setForeground(switch (bay.getStatus()) {
            case CHARGING -> new Color(0, 130, 60);
            case FAULT -> Color.RED;
            default -> Color.DARK_GRAY;
        });
        if (vehicle == null) {
            vehicleLabel.setText("Vehicle: -");
            socBar.setValue(0);
            socBar.setString("empty");
        } else {
            vehicleLabel.setText("Vehicle: " + vehicle.getPlateNumber() + " (" + vehicle.getVehicleClass() + ")");
            socBar.setValue((int) Math.round(vehicle.getCurrentSocPercent()));
            socBar.setString(String.format("SoC %.1f%%", vehicle.getCurrentSocPercent()));
        }
        powerLabel.setText(String.format("Grid %.1f kW | Connector %.1f C",
                hub.getBayAllocationKw(bayIndex), bay.getConnectorTemperatureC()));
        disconnectButton.setEnabled(vehicle != null);
    }
}

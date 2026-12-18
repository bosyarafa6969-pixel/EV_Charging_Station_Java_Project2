package ev.ui.gui;

import ev.billing.TariffMode;
import ev.charger.ChargerUnit;
import ev.load.LoadBalancingPolicy;
import ev.station.ChargingHubController;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.List;

/**
 * Bonus: desktop dashboard with a live bay monitor (SoC progress bars), a master grid load meter and
 * one-click breaker reset. Everything runs on the Swing event thread.
 */
public class HubDashboardFrame extends JFrame {
    private static final int AUTO_RUN_DELAY_MS = 400;

    private final ChargingHubController hub;
    private final List<BayPanel> bayPanels = new ArrayList<>();
    private final JLabel clockLabel = new JLabel();
    private final JLabel breakerLabel = new JLabel();
    private final JLabel revenueLabel = new JLabel();
    private final JLabel loadLabel = new JLabel();
    private final JProgressBar gridLoadBar = new JProgressBar(0, 100);
    private final JLabel queueLabel = new JLabel();
    private final JLabel solarLabel = new JLabel();
    private final JTextArea eventLog = new JTextArea(9, 60);
    private final Timer autoRunTimer;

    public static void launch(ChargingHubController hub) {
        SwingUtilities.invokeLater(() -> new HubDashboardFrame(hub).setVisible(true));
    }

    public HubDashboardFrame(ChargingHubController hub) {
        super("EV Charging Hub - Live Dashboard");
        this.hub = hub;
        this.autoRunTimer = new Timer(AUTO_RUN_DELAY_MS, e -> {
            hub.stepSimulation(1);
            refresh();
        });
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                autoRunTimer.stop();
                hub.persistState();
                dispose();
                System.exit(0);
            }
        });
        setLayout(new BorderLayout(8, 8));
        add(buildHeader(), BorderLayout.NORTH);
        add(buildBayGrid(), BorderLayout.CENTER);
        add(buildSidePanel(), BorderLayout.EAST);
        add(buildLogPanel(), BorderLayout.SOUTH);
        pack();
        setLocationRelativeTo(null);
        refresh();
    }

    // ------------------------------------------------------------------ layout

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout(8, 4));
        header.setBorder(BorderFactory.createEmptyBorder(8, 8, 0, 8));
        JPanel labels = new JPanel(new FlowLayout(FlowLayout.LEFT, 18, 2));
        Font bold = clockLabel.getFont().deriveFont(Font.BOLD, 14f);
        for (JLabel label : new JLabel[] {clockLabel, breakerLabel, revenueLabel, solarLabel}) {
            label.setFont(bold);
            labels.add(label);
        }
        JPanel meter = new JPanel(new BorderLayout(6, 2));
        meter.setBorder(BorderFactory.createTitledBorder("Master grid load"));
        gridLoadBar.setStringPainted(true);
        meter.add(gridLoadBar, BorderLayout.CENTER);
        meter.add(loadLabel, BorderLayout.EAST);
        header.add(labels, BorderLayout.NORTH);
        header.add(meter, BorderLayout.CENTER);
        return header;
    }

    private JPanel buildBayGrid() {
        JPanel grid = new JPanel(new GridLayout(0, 2, 8, 8));
        grid.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 0));
        List<ChargerUnit> chargers = hub.getChargers();
        for (int i = 0; i < chargers.size(); i++) {
            ChargerUnit bay = chargers.get(i);
            BayPanel panel = new BayPanel(i, bay, () -> disconnect(bay.getBayId()));
            bayPanels.add(panel);
            grid.add(panel);
        }
        return grid;
    }

    private JPanel buildSidePanel() {
        JPanel side = new JPanel();
        side.setLayout(new BoxLayout(side, BoxLayout.Y_AXIS));
        side.setBorder(BorderFactory.createTitledBorder("Controls"));

        side.add(button("Random EV arrival", () -> hub.generateRandomArrival()));
        side.add(button("Step 1 min", () -> hub.stepSimulation(1)));
        side.add(button("Step 15 min", () -> hub.stepSimulation(15)));

        JToggleButton autoRun = new JToggleButton("Auto-run");
        autoRun.setAlignmentX(LEFT_ALIGNMENT);
        autoRun.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        autoRun.addActionListener(e -> {
            if (autoRun.isSelected()) {
                autoRunTimer.start();
            } else {
                autoRunTimer.stop();
            }
        });
        side.add(autoRun);

        JComboBox<TariffMode> tariffBox = new JComboBox<>(TariffMode.values());
        tariffBox.setSelectedItem(hub.getEngineer().getActiveTariffMode());
        tariffBox.addActionListener(e -> {
            hub.switchTariffMode((TariffMode) tariffBox.getSelectedItem());
            refresh();
        });
        side.add(labelled("Tariff", tariffBox));

        JComboBox<LoadBalancingPolicy> policyBox = new JComboBox<>(LoadBalancingPolicy.values());
        policyBox.setSelectedItem(hub.getLoadBalancer().getPolicy());
        policyBox.addActionListener(e -> {
            hub.setLoadBalancingPolicy((LoadBalancingPolicy) policyBox.getSelectedItem());
            refresh();
        });
        side.add(labelled("Policy", policyBox));

        JCheckBox solarBox = new JCheckBox("Solar PV + battery buffer", hub.getSolarBuffer().isEnabled());
        solarBox.setAlignmentX(LEFT_ALIGNMENT);
        solarBox.addActionListener(e -> {
            hub.setSolarBufferEnabled(solarBox.isSelected());
            refresh();
        });
        side.add(solarBox);

        JTextField plateField = new JTextField(8);
        side.add(labelled("VIP plate", plateField));
        side.add(button("Reserve Ultra-Fast bay", () -> {
            String plate = plateField.getText().trim();
            if (!plate.isEmpty()) {
                hub.reserveUltraFastBay(plate);
            }
        }));

        side.add(button("Simulate grid surge", () -> {
            hub.injectGridSurge();
            hub.stepSimulation(1);
        }));
        side.add(button("Overheat bay 5", () -> {
            if (hub.injectConnectorOverheat(5)) {
                hub.stepSimulation(1);
            }
        }));
        JButton reset = button("RESET BREAKER", hub::resetBreakerFault);
        reset.setForeground(new Color(160, 0, 0));
        side.add(reset);

        queueLabel.setAlignmentX(LEFT_ALIGNMENT);
        queueLabel.setBorder(BorderFactory.createEmptyBorder(6, 2, 2, 2));
        side.add(queueLabel);
        side.setPreferredSize(new Dimension(250, 540));
        return side;
    }

    private JScrollPane buildLogPanel() {
        eventLog.setEditable(false);
        eventLog.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        JScrollPane scroll = new JScrollPane(eventLog);
        scroll.setBorder(BorderFactory.createTitledBorder("Events and receipts"));
        return scroll;
    }

    private JButton button(String text, Runnable action) {
        JButton button = new JButton(text);
        button.setAlignmentX(LEFT_ALIGNMENT);
        button.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        button.addActionListener(e -> {
            try {
                action.run();
            } catch (IllegalArgumentException | IllegalStateException ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "Action failed", JOptionPane.WARNING_MESSAGE);
            }
            refresh();
        });
        return button;
    }

    private JPanel labelled(String text, java.awt.Component component) {
        JPanel row = new JPanel(new BorderLayout(6, 0));
        row.setAlignmentX(LEFT_ALIGNMENT);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        row.add(new JLabel(text), BorderLayout.WEST);
        row.add(component, BorderLayout.CENTER);
        return row;
    }

    private void disconnect(int bayId) {
        hub.disconnectVehicle(bayId);
        refresh();
    }

    // ----------------------------------------------------------------- refresh

    private void refresh() {
        clockLabel.setText("Time " + hub.getClockText());
        boolean tripped = hub.getEngineer().isBreakerTripped();
        breakerLabel.setText("Breaker: " + hub.getEngineer().getMainBreakerState());
        breakerLabel.setForeground(tripped ? Color.RED : new Color(0, 130, 60));
        revenueLabel.setText("Revenue today: $" + hub.getEngineer().getTotalDailyRevenue().toPlainString());
        solarLabel.setText(hub.getSolarBuffer().isEnabled()
                ? String.format("Solar %.0f kW | Battery %.0f kWh",
                        hub.getSolarBuffer().getSolarOutputKw(hub.getClockMinuteOfDay()),
                        hub.getSolarBuffer().getStoredEnergyKwh())
                : "Solar: off");

        int utilization = (int) Math.round(hub.getGridUtilizationPercent());
        gridLoadBar.setValue(Math.min(100, utilization));
        gridLoadBar.setString(utilization + "%");
        gridLoadBar.setForeground(utilization >= 95 ? Color.RED : utilization >= 75 ? Color.ORANGE : new Color(0, 150, 70));
        loadLabel.setText(String.format("%.1f / %.1f kW", hub.getLivePowerDrawKw(), hub.getEffectiveGridLimitKw()));

        for (BayPanel panel : bayPanels) {
            panel.refresh(hub);
        }
        queueLabel.setText("<html>Waiting queue: " + hub.getWaitingQueue().size()
                + "<br>Energy: " + String.format("%.2f", hub.getTotalEnergyDispensedKwh()) + " kWh"
                + "<br>Sessions: " + hub.getCompletedSessions() + "</html>");

        for (String event : hub.drainRecentEvents()) {
            eventLog.append(event + "\n");
        }
        eventLog.setCaretPosition(eventLog.getDocument().getLength());
    }
}

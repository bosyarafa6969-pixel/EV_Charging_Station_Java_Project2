package ev.vehicle;

/** Compact EV: 45.0 kWh battery, accepts up to 50.0 kW. */
public class CompactEV extends ElectricVehicle {
    private static final long serialVersionUID = 1L;
    public static final double BATTERY_CAPACITY_KWH = 45.0;
    public static final double MAX_ACCEPTED_POWER_KW = 50.0;

    public CompactEV(String plateNumber, double currentSocPercent) {
        this(plateNumber, currentSocPercent, PriorityTier.STANDARD);
    }

    public CompactEV(String plateNumber, double currentSocPercent, PriorityTier priorityTier) {
        super(plateNumber, BATTERY_CAPACITY_KWH, currentSocPercent, MAX_ACCEPTED_POWER_KW, priorityTier);
    }

    @Override
    public String getVehicleClass() {
        return "Compact EV";
    }
}

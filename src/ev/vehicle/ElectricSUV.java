package ev.vehicle;

/** Electric SUV: 80.0 kWh battery, accepts up to 120.0 kW. */
public class ElectricSUV extends ElectricVehicle {
    private static final long serialVersionUID = 1L;
    public static final double BATTERY_CAPACITY_KWH = 80.0;
    public static final double MAX_ACCEPTED_POWER_KW = 120.0;

    public ElectricSUV(String plateNumber, double currentSocPercent) {
        this(plateNumber, currentSocPercent, PriorityTier.STANDARD);
    }

    public ElectricSUV(String plateNumber, double currentSocPercent, PriorityTier priorityTier) {
        super(plateNumber, BATTERY_CAPACITY_KWH, currentSocPercent, MAX_ACCEPTED_POWER_KW, priorityTier);
    }

    @Override
    public String getVehicleClass() {
        return "Electric SUV";
    }
}

package ev.vehicle;

/** Commercial Van: 120.0 kWh battery, accepts up to 150.0 kW. */
public class CommercialVan extends ElectricVehicle {
    private static final long serialVersionUID = 1L;
    public static final double BATTERY_CAPACITY_KWH = 120.0;
    public static final double MAX_ACCEPTED_POWER_KW = 150.0;

    public CommercialVan(String plateNumber, double currentSocPercent) {
        this(plateNumber, currentSocPercent, PriorityTier.PRIORITY);
    }

    public CommercialVan(String plateNumber, double currentSocPercent, PriorityTier priorityTier) {
        super(plateNumber, BATTERY_CAPACITY_KWH, currentSocPercent, MAX_ACCEPTED_POWER_KW, priorityTier);
    }

    @Override
    public String getVehicleClass() {
        return "Commercial Van";
    }
}

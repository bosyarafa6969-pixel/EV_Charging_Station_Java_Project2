package ElectricalVechical;
public class CommercialVan extends ElectricVehicle {
    public CommercialVan(String plate, double stateOfCharg, int priority) {
        super(plate, 120.0, stateOfCharg, 150.0, priority);
    }

        public String getVehicleClass() {
        return "Commercial Van";
    }
}

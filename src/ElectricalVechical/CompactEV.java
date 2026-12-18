package ElectricalVechical;
public class CompactEV extends ElectricVehicle {
    public CompactEV(String plate, double stateOfCharg, int priority) {
        super(plate, 45.0, stateOfCharg, 50.0, priority);
    }

    public String getVehicleClass() {
        return "Compact EV";
    }
}

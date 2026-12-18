package ElectricalVechical;
public class ElectricSUV extends ElectricVehicle {
    public ElectricSUV(String plate, double stateOfCharg, int priority) {
        super(plate, 80.0, stateOfCharg, 120.0, priority);
    }

    public String getVehicleClass() {
        return "Electric SUV";
    }
}

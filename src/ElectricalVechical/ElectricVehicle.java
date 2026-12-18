package ElectricalVechical;

public abstract class ElectricVehicle {
    protected String plate;
    protected double capacity;
    protected double stateOfCharge;
    protected double maxPower;
    protected int priority;

    public ElectricVehicle(String plate, double capacity, double stateOfCharge, double maxPower, int priority) {
        this.plate = plate;
        this.capacity = capacity;
        this.stateOfCharge = stateOfCharge;
        this.maxPower = maxPower;
        this.priority = priority;
    }

    public int getPriority() {
        return priority;
    }

    public double getMaxPower() {
        return maxPower;
    }

    public double getStateOfCharge() {
        return stateOfCharge;
    }

    public double getCapacity() {
        return capacity;
    }

    public String getPlate() {
        return plate;
    }

    public void setStateOfCharge(double stateOfCharge) {
        this.stateOfCharge = stateOfCharge;
    }

    public void setPriority(int priority) {
        this.priority = priority;
    }

    public void charge(double energy) {
        if (energy <= 0 || stateOfCharge >= 100) {
            return;
        }
        stateOfCharge = stateOfCharge + (energy / capacity) * 100;
        if (stateOfCharge > 100) {
            stateOfCharge = 100;
        }
    }

    public double getRequestedPower() {
        if (stateOfCharge >= 100) {
            return 0;
        }
        if (stateOfCharge >= 80) {
            return maxPower * 0.4;
        }
        return maxPower;
    }

    public abstract String getVehicleClass();


}

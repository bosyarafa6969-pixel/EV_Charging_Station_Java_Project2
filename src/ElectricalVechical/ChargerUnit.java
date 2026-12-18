package ElectricalVechical;
public abstract class ChargerUnit {
    protected String id;
    protected double maxPower;
    protected double eff;
    protected double temp;
    protected String status;
    protected ElectricVehicle ev;

    public ChargerUnit(String id, double maxPower, double eff) {
        this.id = id;
        this.maxPower = maxPower;
        this.eff = eff;
        this.temp = 25.0;
        this.status = "AVAILABLE";
        this.ev = null;
    }

    public String getId() {
        return id;
    }

    public double getMaxPower() {
        return maxPower;
    }

    public double getEff() {
        return eff;
    }

    public double getTemp() {
        return temp;
    }

    public String getStatus() {
        return status;
    }

    public ElectricVehicle getEv() {
        return ev;
    }

    public void setTemp(double temp) {
        this.temp = temp;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public abstract String getChargerType();


    public double deliverPower(double power, double hours) {
        if (status.equals("FAULT") || ev == null || power <= 0 || hours <= 0) {
            return 0;
        }
        double usedPower = power;
        if (usedPower> maxPower) {
            usedPower = maxPower;
        }
        double realPower = usedPower * (eff / 100.0);
        double energy = realPower * hours;

        ev.charge(energy);
        updateTemperature(realPower);
        return energy;
    }

    public void updateTemperature(double power) {
        if (power > 0) {
            temp = temp + (power * 0.15);
        } else {
            temp = temp - 3.0;
            if (temp < 25.0) {
                temp = 25.0;
            }
        }
    }

    public void plugIn(ElectricVehicle car) {
        this.ev = car;
        if (car != null) {
            this.status = "CHARGING";
        } else {
            this.status = "AVAILABLE";
        }
    }

    public ElectricVehicle removeCar() {
        ElectricVehicle oldCar = this.ev;
        this.ev = null;
        if (!status.equals("FAULT")) {
            status = "AVAILABLE";
        }
        return oldCar;
    }

}

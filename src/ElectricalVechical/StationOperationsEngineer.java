package ElectricalVechical;
public class StationOperationsEngineer {
    private String id;
    private double gridLimit;
    private String tariff;
    private String breaker;
    private double revenue;

    public StationOperationsEngineer(String id, double gridLimit) {
        this.id = id;
        this.gridLimit = gridLimit;
        this.tariff = "OFF_PEAK";
        this.breaker = "CLOSED";
        this.revenue = 0.0;
    }

    public String getId() {
        return id;
    }

    public double getGridLimit() {
        return gridLimit;
    }

    public String getTariff() {
        return tariff;
    }

    public String getBreaker() {
        return breaker;
    }

    public double getRevenue() {
        return revenue;
    }

    public void switchTariff(String mode) {
        if (mode.equals("PEAK") || mode.equals("OFF_PEAK")) {
            this.tariff = mode;
        }
    }

    public void resetBreaker() {
        this.breaker = "CLOSED";
    }

    public void tripBreaker() {
        this.breaker = "TRIPPED";
    }

    public void addRevenue(double money) {
        if (money > 0) {
            this.revenue = this.revenue + money;
        }
    }

}

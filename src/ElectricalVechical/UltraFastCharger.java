package ElectricalVechical;

public class UltraFastCharger extends ChargerUnit {
    public UltraFastCharger(String id) {
        super(id, 150.0, 96.0);
    }

    @Override
    public String getChargerType() {
        return "Ultra Fast";
    }
}
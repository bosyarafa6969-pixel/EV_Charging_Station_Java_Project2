package ElectricalVechical;
public class DCFastCharger extends ChargerUnit {
    public DCFastCharger(String id) {
        super(id, 100.0, 95.0);
    }

    public String getChargerType() {
        return "DC Fast";
    }
}

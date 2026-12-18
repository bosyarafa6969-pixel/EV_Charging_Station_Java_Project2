package ElectricalVechical;
public class ACStandardCharger extends ChargerUnit {
    public ACStandardCharger(String id) {
        super(id, 22.0, 92.0);
    }

    public String getChargerType() {
        return "AC Standard";
    }
}

package ev.charger;

/** AC Standard bay: 22.0 kW maximum output at 92.0% efficiency. */
public class ACStandardCharger extends ChargerUnit {
    public static final double MAX_OUTPUT_POWER_KW = 22.0;
    public static final double EFFICIENCY_PERCENT = 92.0;

    public ACStandardCharger(int bayId) {
        super(bayId, MAX_OUTPUT_POWER_KW, EFFICIENCY_PERCENT);
    }

    @Override
    public String getChargerType() {
        return "AC Standard";
    }
}

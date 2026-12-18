package ev.charger;

/** DC Fast bay: 100.0 kW maximum output at 95.0% efficiency. */
public class DCFastCharger extends ChargerUnit {
    public static final double MAX_OUTPUT_POWER_KW = 100.0;
    public static final double EFFICIENCY_PERCENT = 95.0;

    public DCFastCharger(int bayId) {
        super(bayId, MAX_OUTPUT_POWER_KW, EFFICIENCY_PERCENT);
    }

    @Override
    public String getChargerType() {
        return "DC Fast";
    }
}

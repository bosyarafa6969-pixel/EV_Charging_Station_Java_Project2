package ev.charger;

/** Ultra-Fast bay: 150.0 kW maximum output at 96.0% efficiency. */
public class UltraFastCharger extends ChargerUnit {
    public static final double MAX_OUTPUT_POWER_KW = 150.0;
    public static final double EFFICIENCY_PERCENT = 96.0;

    public UltraFastCharger(int bayId) {
        super(bayId, MAX_OUTPUT_POWER_KW, EFFICIENCY_PERCENT);
    }

    @Override
    public String getChargerType() {
        return "Ultra-Fast";
    }
}

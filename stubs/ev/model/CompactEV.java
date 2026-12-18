package ev.model;

/** STUB for compiling/testing only. */
public class CompactEV extends ElectricVehicle {
    private static final long serialVersionUID = 1L;
    public CompactEV(String plate, double soc, int tier) { super(plate, 45.0, soc, 50.0, tier); }
    public String getVehicleClass() { return "CompactEV"; }
}

package ev.model;

/** STUB for compiling/testing only. */
public class ElectricSUV extends ElectricVehicle {
    private static final long serialVersionUID = 1L;
    public ElectricSUV(String plate, double soc, int tier) { super(plate, 80.0, soc, 120.0, tier); }
    public String getVehicleClass() { return "ElectricSUV"; }
}

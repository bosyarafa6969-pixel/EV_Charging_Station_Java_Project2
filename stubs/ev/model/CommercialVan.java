package ev.model;

/** STUB for compiling/testing only. */
public class CommercialVan extends ElectricVehicle {
    private static final long serialVersionUID = 1L;
    public CommercialVan(String plate, double soc, int tier) { super(plate, 120.0, soc, 150.0, tier); }
    public String getVehicleClass() { return "CommercialVan"; }
}

package ev.station;

import ev.charger.ChargerUnit;
import ev.vehicle.ElectricVehicle;

/** One vehicle's stay in a bay: how much energy it received and for how long. */
public class ChargingSession {
    private final int sessionId;
    private final ElectricVehicle vehicle;
    private final int bayId;
    private final double startSocPercent;
    private final int startMinute;
    private double energyDeliveredKwh;

    public ChargingSession(int sessionId, ElectricVehicle vehicle, ChargerUnit bay, int startMinute) {
        this.sessionId = sessionId;
        this.vehicle = vehicle;
        this.bayId = bay.getBayId();
        this.startSocPercent = vehicle.getCurrentSocPercent();
        this.startMinute = startMinute;
    }

    public void addEnergyKwh(double energyKwh) {
        if (energyKwh > 0) {
            energyDeliveredKwh += energyKwh;
        }
    }

    public int getDurationMinutes(int nowMinute) {
        return Math.max(0, nowMinute - startMinute);
    }

    public int getSessionId() {
        return sessionId;
    }

    public ElectricVehicle getVehicle() {
        return vehicle;
    }

    public int getBayId() {
        return bayId;
    }

    public double getStartSocPercent() {
        return startSocPercent;
    }

    public double getEnergyDeliveredKwh() {
        return energyDeliveredKwh;
    }
}

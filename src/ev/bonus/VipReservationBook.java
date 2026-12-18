package ev.bonus;

import ev.charger.ChargerUnit;
import ev.charger.UltraFastCharger;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Bonus: lets a vehicle reserve an Ultra-Fast bay in advance; other vehicles cannot take it meanwhile. */
public class VipReservationBook {
    public static final int DEFAULT_HOLD_MINUTES = 60;

    private final Map<String, Reservation> reservationsByPlate = new LinkedHashMap<>();

    /** Reserves the first free, unreserved Ultra-Fast bay. Empty if none is free or the plate already has one. */
    public Optional<Reservation> reserveUltraFastBay(String plateNumber, List<ChargerUnit> bays,
                                                     int nowMinute, int holdMinutes) {
        if (plateNumber == null || plateNumber.isBlank() || reservationsByPlate.containsKey(plateNumber)) {
            return Optional.empty();
        }
        for (ChargerUnit bay : bays) {
            if (bay instanceof UltraFastCharger && bay.isAvailable() && !isBayReserved(bay.getBayId())) {
                Reservation reservation = new Reservation(plateNumber, bay.getBayId(), nowMinute + holdMinutes);
                reservationsByPlate.put(plateNumber, reservation);
                return Optional.of(reservation);
            }
        }
        return Optional.empty();
    }

    public Optional<Reservation> findForPlate(String plateNumber) {
        return Optional.ofNullable(reservationsByPlate.get(plateNumber));
    }

    public boolean isBayReserved(int bayId) {
        return reservationsByPlate.values().stream().anyMatch(r -> r.bayId() == bayId);
    }

    /** True when the bay is reserved for a different plate than the one asking. */
    public boolean isReservedForOther(int bayId, String plateNumber) {
        return reservationsByPlate.values().stream()
                .anyMatch(r -> r.bayId() == bayId && !r.plateNumber().equals(plateNumber));
    }

    public boolean cancel(String plateNumber) {
        return reservationsByPlate.remove(plateNumber) != null;
    }

    /** Removes and returns the reservations that ran out. */
    public List<Reservation> expire(int nowMinute) {
        List<Reservation> expired = new ArrayList<>();
        for (Reservation reservation : new ArrayList<>(reservationsByPlate.values())) {
            if (nowMinute >= reservation.expiresAtMinute()) {
                reservationsByPlate.remove(reservation.plateNumber());
                expired.add(reservation);
            }
        }
        return expired;
    }

    public List<Reservation> getReservations() {
        return new ArrayList<>(reservationsByPlate.values());
    }
}

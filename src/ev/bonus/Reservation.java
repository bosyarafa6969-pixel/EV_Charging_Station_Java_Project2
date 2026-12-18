package ev.bonus;

/** A VIP's claim on one Ultra-Fast bay until the given simulation minute. */
public record Reservation(String plateNumber, int bayId, int expiresAtMinute) {
}

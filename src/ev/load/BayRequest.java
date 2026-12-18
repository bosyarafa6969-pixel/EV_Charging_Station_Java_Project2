package ev.load;

import ev.vehicle.PriorityTier;

/**
 * What one charging bay asks from the grid in the current interval.
 *
 * @param bayIndex     position of the bay in the hub's bay list
 * @param demandKw     grid power the bay wants (charger losses included)
 * @param priorityTier tier of the connected vehicle
 * @param arrivalOrder plug-in sequence number (lower = arrived earlier)
 */
public record BayRequest(int bayIndex, double demandKw, PriorityTier priorityTier, long arrivalOrder) {
}

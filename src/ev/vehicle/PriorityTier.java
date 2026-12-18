package ev.vehicle;

/** Charging priority of a vehicle; a higher rank is served first by the PRIORITY_FIRST policy. */
public enum PriorityTier {
    STANDARD(1),
    PRIORITY(2),
    VIP(3);

    private final int rank;

    PriorityTier(int rank) {
        this.rank = rank;
    }

    public int getRank() {
        return rank;
    }
}

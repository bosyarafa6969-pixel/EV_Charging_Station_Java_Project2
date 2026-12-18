package ev.load;

import java.util.Comparator;

/** Higher priority tiers are filled completely first; equal tiers are served in arrival order. */
public class PriorityFirstStrategy extends OrderedFillStrategy {

    @Override
    protected Comparator<BayRequest> servingOrder() {
        return Comparator.comparingInt((BayRequest r) -> r.priorityTier().getRank()).reversed()
                .thenComparingLong(BayRequest::arrivalOrder);
    }
}

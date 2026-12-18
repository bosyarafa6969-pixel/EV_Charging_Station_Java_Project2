package ev.load;

import java.util.Comparator;

/** First come, first served: bays that plugged in earlier are filled completely before later ones. */
public class FifoStrategy extends OrderedFillStrategy {

    @Override
    protected Comparator<BayRequest> servingOrder() {
        return Comparator.comparingLong(BayRequest::arrivalOrder);
    }
}

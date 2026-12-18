package ev.load;

import java.util.List;

/** Strategy pattern: HOW a limited power budget is shared between competing bays. */
public interface AllocationStrategy {

    /**
     * @param requests all bays that want power
     * @param budgetKw power available to share
     * @return granted grid kW, one value per request in the same order, never above the request's demand
     */
    double[] distribute(List<BayRequest> requests, double budgetKw);
}

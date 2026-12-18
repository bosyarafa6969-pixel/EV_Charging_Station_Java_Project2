package ev.load;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Template for strategies that serve bays one after another in a fixed order until the budget is used up. */
abstract class OrderedFillStrategy implements AllocationStrategy {

    protected abstract Comparator<BayRequest> servingOrder();

    @Override
    public double[] distribute(List<BayRequest> requests, double budgetKw) {
        double[] granted = new double[requests.size()];
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < requests.size(); i++) {
            order.add(i);
        }
        order.sort((a, b) -> servingOrder().compare(requests.get(a), requests.get(b)));

        double remaining = budgetKw;
        for (int index : order) {
            granted[index] = Math.min(requests.get(index).demandKw(), Math.max(0.0, remaining));
            remaining -= granted[index];
        }
        return granted;
    }
}

package ev.load;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Every bay gets the same ceiling Peq = Pmax / Ba (Pmax = transformer limit, Ba = active bays).
 * A bay that needs less than Peq keeps only what it needs; the unused part is shared among the rest.
 */
public class EqualShareStrategy implements AllocationStrategy {

    @Override
    public double[] distribute(List<BayRequest> requests, double budgetKw) {
        double[] granted = new double[requests.size()];
        List<Integer> byDemand = new ArrayList<>();
        for (int i = 0; i < requests.size(); i++) {
            byDemand.add(i);
        }
        byDemand.sort(Comparator.comparingDouble(i -> requests.get(i).demandKw()));

        double remaining = budgetKw;
        int bayCount = byDemand.size();
        for (int position = 0; position < byDemand.size(); position++) {
            int index = byDemand.get(position);
            double ceiling = remaining / (bayCount - position);
            granted[index] = Math.min(requests.get(index).demandKw(), ceiling);
            remaining -= granted[index];
        }
        return granted;
    }
}

package org.example.loadbalancing;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public class RoundRobinStrategy implements LoadBalancingStrategy {
    private final AtomicInteger currentIndex;

    public RoundRobinStrategy() {
        this.currentIndex = new AtomicInteger(0);
    }

    @Override
    public String getNextInstance(List<String> activeInstances) {
        if (activeInstances.isEmpty()) {
            return null;
        }
        int index = currentIndex.updateAndGet(val -> (val + 1) % activeInstances.size());
        return activeInstances.get(index);
    }
}

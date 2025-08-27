package org.example.loadbalancing;

import java.util.List;

public interface LoadBalancingStrategy {
    String getNextInstance(List<String> activeInstances);
}

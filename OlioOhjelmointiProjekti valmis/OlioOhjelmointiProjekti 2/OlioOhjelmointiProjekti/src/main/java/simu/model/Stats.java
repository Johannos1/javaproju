package simu.model;

/**
 * Accumulates simulation statistics.
 */
public class Stats {
    public int arrived = 0;              // Total customers entered
    public int served = 0;               // Total customers served (left)
    public int rejected = 0;             // Customers rejected (queue full)
    public int maxQueueLength = 0;       // Longest queue ever seen

    public double totalWaitingTime = 0;
    public double queueLengthArea = 0;   // sum of (queueSize * deltaTime)
    public double lastQueueChangeTime = 0;

    public void onArrival(int currentQueueSize) {
        arrived++;
        if (currentQueueSize > maxQueueLength) {
            maxQueueLength = currentQueueSize;
        }
    }

    public void onCustomerServed(double waitingTime) {
        served++;
        totalWaitingTime += waitingTime;
    }

    public double avgWaitingTime() {
        return served == 0 ? 0 : totalWaitingTime / served;
    }

    public void onRejection() {
        rejected++;
    }
}

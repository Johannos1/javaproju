package simu.framework;

import simu.model.EventType;

public class ArrivalProcess {
    private final java.util.Random generator;
    private final double mean;
    private final EventList eventList;
    private final EventType type;

    public ArrivalProcess(double mean, EventList tl, EventType type) {
        this.mean = mean;
        this.generator = new java.util.Random();
        this.eventList = tl;
        this.type = type;
    }

    public void generateNext() {
        double interArrival = -mean * Math.log(1.0 - generator.nextDouble());
        Event t = new Event(type, Clock.getInstance().getTime() + interArrival);
        eventList.add(t);
    }

    /**
     * Like generateNext() but guarantees the event is scheduled no earlier
     * than {@code earliestTime} (used to skip to bank opening time).
     */
    public void generateNextFrom(double earliestTime) {
        double interArrival = -mean * Math.log(1.0 - generator.nextDouble());
        double eventTime = Math.max(earliestTime, Clock.getInstance().getTime()) + interArrival;
        Event t = new Event(type, eventTime);
        eventList.add(t);
    }
}

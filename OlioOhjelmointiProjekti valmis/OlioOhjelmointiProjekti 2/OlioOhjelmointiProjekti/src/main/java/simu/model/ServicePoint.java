package simu.model;

import simu.framework.BankSchedule;
import simu.framework.Clock;
import simu.framework.Event;
import simu.framework.EventList;
import simu.framework.Trace;

import java.util.LinkedList;
import java.util.Random;

/**
 * Represents one bank teller (service point).
 */
public class ServicePoint {
    private final LinkedList<Customer> queue = new LinkedList<>();
    private final Random generator;
    private final double serviceMean;
    private final EventList eventList;
    private final EventType scheduledEventType;

    private boolean reserved = false;

    private static final int MAX_QUEUE = 10;

    // Statistics
    private double busyTime = 0;
    private double busyStart = 0;
    private int customersServed = 0;

    public ServicePoint(double serviceMean, EventList tl, EventType type) {
        this.serviceMean = serviceMean;
        this.generator = new Random();
        this.eventList = tl;
        this.scheduledEventType = type;
    }

    /** Adds customer to queue. Returns false if queue is full (at MAX_QUEUE waiting). */
    public boolean addQueue(Customer a) {
        if (waitingCount() >= MAX_QUEUE) return false;
        queue.add(a);
        return true;
    }

    public Customer removeQueue() {
        reserved = false;
        double now = Clock.getInstance().getTime();
        busyTime += (now - busyStart);
        customersServed++;
        Customer c = queue.poll();
        if (c != null) c.setDepartureTime(now);
        return c;
    }

    public void beginService() {
        if (queue.isEmpty()) return;
        Trace.out(Trace.Level.INFO, "Starting service at: " + scheduledEventType);
        reserved = true;
        busyStart = Clock.getInstance().getTime();

        Customer c = queue.peek();
        c.setServiceStartTime(busyStart);

        double serviceTime = -serviceMean * Math.log(1.0 - generator.nextDouble());
        double eventTime = Clock.getInstance().getTime() + serviceTime;
        
        // If the event would occur during closing hours, reschedule it for when the bank reopens
        if (!BankSchedule.isOpen(eventTime)) {
            eventTime = BankSchedule.nextOpeningTime(eventTime);
        }
        
        eventList.add(new Event(scheduledEventType, eventTime));
    }

    public boolean isReserved() { return reserved; }
    public boolean isOnQueue() { return !queue.isEmpty(); }
    public int queueLength() { return queue.size(); }
    /** Number of customers waiting (excludes the one currently in service). */
    public int waitingCount() { return reserved ? Math.max(0, queue.size() - 1) : queue.size(); }
    public Customer getFirst() { return queue.peek(); }

    public int getCustomersServed() { return customersServed; }

    public double getBusyTimeUntil(double time) {
        if (!reserved) {
            return busyTime;
        }
        return busyTime + Math.max(0, time - busyStart);
    }

    public double getUtilisation(double totalSimTime) {
        if (totalSimTime <= 0) return 0.0;
        return getBusyTimeUntil(Clock.getInstance().getTime()) / totalSimTime;
    }

    public void reset() {
        queue.clear();
        reserved = false;
        busyTime = 0;
        customersServed = 0;
    }
}

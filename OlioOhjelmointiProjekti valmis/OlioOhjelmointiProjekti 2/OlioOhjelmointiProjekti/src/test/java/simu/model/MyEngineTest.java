package simu.model;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import simu.framework.Clock;
import simu.framework.Event;
import simu.framework.EventList;

import static org.junit.jupiter.api.Assertions.*;

class MyEngineTest {

    @BeforeEach
    void resetClock() {
        Clock.getInstance().setTime(0);
        Customer.resetIdCounter();
    }

    /** Event ordering: earlier event should come first in EventList. */
    @Test
    void eventCompareTo_earlierFirst() {
        simu.framework.Event e1 = new simu.framework.Event(EventType.ARRIVAL, 5.0);
        simu.framework.Event e2 = new simu.framework.Event(EventType.ARRIVAL, 3.0);
        assertTrue(e2.compareTo(e1) < 0, "Earlier event should compare less than later");
    }

    /** EventList should return events in time order. */
    @Test
    void eventList_orderedByTime() {
        EventList list = new EventList();
        list.add(new Event(EventType.TELLER0_END, 10.0));
        list.add(new Event(EventType.ARRIVAL,     2.0));
        list.add(new Event(EventType.TELLER1_END, 7.0));

        assertEquals(2.0, list.remove().getTime());
        assertEquals(7.0, list.remove().getTime());
        assertEquals(10.0, list.remove().getTime());
    }

    /** ServicePoint: addQueue then beginService schedules a departure event. */
    @Test
    void servicePoint_beginService_schedulesEvent() {
        EventList list = new EventList();
        ServicePoint sp = new ServicePoint(1.0, list, EventType.TELLER0_END);

        Customer c = new Customer();
        sp.addQueue(c);
        assertFalse(sp.isReserved());

        sp.beginService();
        assertTrue(sp.isReserved());
        assertFalse(list.isEmpty(), "beginService should add departure event to eventList");
    }

    /** Stats accumulate correctly. */
    @Test
    void stats_arrivedAndServed() {
        Stats stats = new Stats();
        stats.onArrival(0);
        stats.onArrival(1);
        stats.onCustomerServed(2.5);

        assertEquals(2, stats.arrived);
        assertEquals(1, stats.served);
        assertEquals(1, stats.maxQueueLength);
        assertEquals(2.5, stats.avgWaitingTime(), 0.001);
    }

    /** Customer waiting time = serviceStart - arrivalTime. */
    @Test
    void customer_waitingTime() {
        Clock.getInstance().setTime(3.0);
        Customer c = new Customer();
        c.setServiceStartTime(8.0);
        assertEquals(5.0, c.getWaitingTime(), 0.001);
    }
}

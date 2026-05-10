package simu.framework;

import controller.IControllerMtoV;
import simu.model.ServicePoint;

public abstract class Engine extends Thread implements IEngine {

    private static final double TIME_STEP_MINUTES = 1.0;
    private static final double EVENT_TIME_EPSILON = 1e-9;

    private double simulationTime = 0;
    private volatile long delay = 0;
    private Clock clock;

    protected EventList eventList;
    protected ServicePoint[] servicePoints;
    protected IControllerMtoV controller;

    public Engine(IControllerMtoV controller) {
        this.controller = controller;
        clock = Clock.getInstance();
        eventList = new EventList();
    }

    @Override
    public void setSimulationTime(double time) {
        simulationTime = time;
    }

    @Override
    public void setDelay(long time) {
        this.delay = time;
    }

    @Override
    public long getDelay() {
        return delay;
    }

    @Override
    public void run() {
        // Clock is a singleton, so it must be reset for every new simulation run.
        clock.setTime(0);
        initialization();

        while (simulate()) {
            delay();
            clock.setTime(currentTime());
            runBEvents();
            tryCEvents();
            afterTimeStep();
        }

        results();
    }

    private void runBEvents() {
        while (!eventList.isEmpty() && eventList.getNextTime() <= clock.getTime() + EVENT_TIME_EPSILON) {
            runEvent(eventList.remove());
        }
    }

    private void tryCEvents() {
        for (ServicePoint p : servicePoints) {
            if (!p.isReserved() && p.isOnQueue()) {
                p.beginService();
            }
        }
    }

    private double currentTime() {
        double nextByStep = clock.getTime() + TIME_STEP_MINUTES;
        if (eventList.isEmpty()) {
            return Math.min(nextByStep, simulationTime);
        }
        return Math.min(nextByStep, eventList.getNextTime());
    }

    private boolean simulate() {
        Trace.out(Trace.Level.INFO, "Time is: " + clock.getTime());
        return !Thread.currentThread().isInterrupted() && clock.getTime() < simulationTime;
    }

    private void delay() {
        Trace.out(Trace.Level.INFO, "Delay " + delay);
        try {
            long sleepTime = Math.max(0, delay);
            if (sleepTime > 0) {
                sleep(sleepTime);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    protected abstract void initialization();
    protected abstract void runEvent(Event t);
    protected abstract void results();

    protected void afterTimeStep() {
    }
}

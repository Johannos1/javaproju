package simu.model;

public class Customer {
    private static int nextId = 1;

    private final int id;
    private final double arrivalTime;
    private double serviceStartTime;
    private double departureTime;

    public Customer() {
        this.id = nextId++;
        this.arrivalTime = simu.framework.Clock.getInstance().getTime();
    }

    public static void resetIdCounter() { nextId = 1; }

    public int getId() { return id; }
    public double getArrivalTime() { return arrivalTime; }
    public double getServiceStartTime() { return serviceStartTime; }
    public void setServiceStartTime(double t) { this.serviceStartTime = t; }
    public double getDepartureTime() { return departureTime; }
    public void setDepartureTime(double t) { this.departureTime = t; }

    public double getWaitingTime() {
        return serviceStartTime - arrivalTime;
    }
}

package controller;

/** Interface for the Model → View direction. Engine calls these. */
public interface IControllerMtoV {
    void showEndTime(double time);
    void visualiseCustomer();
    void showStats(String text);
    void updateServicePointView(int totalArrived, String[] pointNames, int[] queueLengths, int[] servedCounts);
    void updateCustomerCounts(int entered, int left);
    void persistSimulationStats(
            String simulationId,
            int simulationWeek,
            double weekStartMinute,
            double weekEndMinute,
            double simTime,
            int arrived,
            int served,
            int rejected,
            int maxQueueLength,
            double avgWaitingTime,
            double avgUtilisation,
            int[] tellerServed,
            double[] tellerUtilisation
    );
    String loadHistoryReport();
    void updateLiveChart(double simTime, int arrived, int served, int rejected);
    void clearLiveChart();
    void updateDayNightStatus(String simTimeLabel, boolean bankOpen);
}

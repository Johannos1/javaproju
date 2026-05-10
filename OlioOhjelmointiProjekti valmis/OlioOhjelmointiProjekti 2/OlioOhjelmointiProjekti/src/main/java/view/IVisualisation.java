package view;

public interface IVisualisation {
    void clearDisplay();
    void newCustomer();
    void updateServicePointView(int totalArrived, String[] pointNames, int[] queueLengths, int[] servedCounts);
    void setDayNightStatus(String simTimeLabel, boolean bankOpen);
}

package view;

public interface ISimulatorUI {
    double getTime();
    long getDelay();
    double getArrivalMean();
    double getServiceMean();
    double getPrecheckMean();
    double getAftercareMean();
    double getConsultationMean();
    void setEndingTime(double time);
    void setStats(String text);
    void updateCustomerCounts(int entered, int left);
    IVisualisation getVisualisation();
    StatsChart getStatsChart();
}

package controller;

import javafx.application.Platform;
import simu.framework.DataRepository;
import simu.framework.IEngine;
import simu.framework.SimulationDatabase;
import simu.model.MyEngine;
import view.ISimulatorUI;

import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public class Controller implements IControllerVtoM, IControllerMtoV {

    private IEngine engine;
    private ISimulatorUI ui;
    private final ExecutorService persistenceExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "simulation-db-writer");
        t.setDaemon(true);
        return t;
    });

    public Controller(ISimulatorUI ui) {
        this.ui = ui;
        Runtime.getRuntime().addShutdownHook(new Thread(() -> persistenceExecutor.shutdown(), "simulation-db-writer-shutdown"));
    }

    /* ---- UI → Model ---- */

    @Override
    public void startSimulation() {
        MyEngine myEngine = new MyEngine(this);
        myEngine.setArrivalMean(ui.getArrivalMean());
        myEngine.setServiceMean(ui.getServiceMean());
        myEngine.setPrecheckMean(ui.getPrecheckMean());
        myEngine.setAftercareMean(ui.getAftercareMean());
        myEngine.setConsultationMean(ui.getConsultationMean());
        engine = myEngine;
        engine.setSimulationTime(ui.getTime());
        engine.setDelay(ui.getDelay());
        ui.getVisualisation().clearDisplay();
        ui.getStatsChart().clearLive();
        ((Thread) engine).start();
    }

    @Override
    public void stopSimulation() {
        if (engine instanceof Thread) {
            ((Thread) engine).interrupt();
        }
    }

    public long increaseDelay() {
        if (engine == null) {
            return -1;
        }
        long newDelay = Math.min(1000, engine.getDelay() + 50);
        engine.setDelay(newDelay);
        return newDelay;
    }

    public long decreaseDelay() {
        if (engine == null) {
            return -1;
        }
        long newDelay = Math.max(0, engine.getDelay() - 50);
        engine.setDelay(newDelay);
        return newDelay;
    }

    /* ---- Model → View (called from engine thread → must use Platform.runLater) ---- */

    @Override
    public void showEndTime(double time) {
        Platform.runLater(() -> ui.setEndingTime(time));
    }

    @Override
    public void visualiseCustomer() {
        Platform.runLater(() -> ui.getVisualisation().newCustomer());
    }

    @Override
    public void showStats(String text) {
        Platform.runLater(() -> ui.setStats(text));
    }

    @Override
    public void updateServicePointView(int totalArrived, String[] pointNames, int[] queueLengths, int[] servedCounts) {
        Platform.runLater(() -> ui.getVisualisation().updateServicePointView(totalArrived, pointNames, queueLengths, servedCounts));
    }

    @Override
    public void updateCustomerCounts(int entered, int left) {
        Platform.runLater(() -> ui.updateCustomerCounts(entered, left));
    }

    @Override
    public void persistSimulationStats(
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
    ) {
            final int[] tellerServedCopy = tellerServed == null ? null : Arrays.copyOf(tellerServed, tellerServed.length);
            final double[] tellerUtilisationCopy = tellerUtilisation == null ? null : Arrays.copyOf(tellerUtilisation, tellerUtilisation.length);

            persistenceExecutor.submit(() -> SimulationDatabase.saveRun(
                simulationId,
                simulationWeek,
                weekStartMinute,
                weekEndMinute,
                simTime,
                arrived,
                served,
                rejected,
                maxQueueLength,
                avgWaitingTime,
                avgUtilisation,
                tellerServedCopy,
                tellerUtilisationCopy
            ));
    }

    @Override
    public String loadHistoryReport() {
        awaitPendingPersistence();
        return SimulationDatabase.getHistoryReport();
    }

    private void awaitPendingPersistence() {
        try {
            Future<?> barrier = persistenceExecutor.submit(() -> { });
            barrier.get();
        } catch (Exception ignored) {
            // Best-effort synchronization; if this fails, fallback to reading current DB state.
        }
    }

    @Override
    public void updateLiveChart(double simTime, int arrived, int served, int rejected) {
        Platform.runLater(() -> ui.getStatsChart().addDataPoint(simTime, arrived, served, rejected));
    }

    @Override
    public void clearLiveChart() {
        ui.getStatsChart().clearLive();
    }

    @Override
    public void updateDayNightStatus(String simTimeLabel, boolean bankOpen) {
        Platform.runLater(() -> ui.getVisualisation().setDayNightStatus(simTimeLabel, bankOpen));
    }

    /* ---- Data Repository ---- */

    public void saveConfig() {
        DataRepository.saveConfig(
                ui.getTime(),
                ui.getDelay(),
                ui.getArrivalMean(),
                ui.getServiceMean(),
                ui.getPrecheckMean(),
                ui.getAftercareMean(),
                ui.getConsultationMean()
        );
    }

    public double[] loadConfig() {
        return DataRepository.loadConfig();
    }

    public void saveResults(String results) {
        DataRepository.saveResults(results);
    }

    public String loadResults() {
        return DataRepository.loadResults();
    }
}

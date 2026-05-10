package view;

import javafx.application.Platform;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.VBox;

import java.util.List;

/**
 * A zoomable/pannable LineChart that shows live simulation statistics
 * (arrived / served / rejected vs. simulated time) and can overlay
 * historical runs loaded from the database.
 *
 * Zoom : scroll wheel on the chart area.
 * Pan  : click-and-drag horizontally on the chart area.
 * Reset: double-click to restore auto-ranging.
 */
public class StatsChart extends VBox {

    private final LineChart<Number, Number> chart;
    private final NumberAxis xAxis;
    private final NumberAxis yAxis;

    // Live series – updated in real time during the current simulation run
    private final XYChart.Series<Number, Number> arrivedSeries  = new XYChart.Series<>();
    private final XYChart.Series<Number, Number> servedSeries   = new XYChart.Series<>();
    private final XYChart.Series<Number, Number> rejectedSeries = new XYChart.Series<>();

    // State for mouse-drag pan
    private double dragStartX;
    private double axisLowerAtDragStart;
    private double axisUpperAtDragStart;

    public StatsChart(double width, double height) {
        xAxis = new NumberAxis();
        xAxis.setLabel("Simulation Time (min)");
        xAxis.setAutoRanging(true);
        xAxis.setForceZeroInRange(false);

        yAxis = new NumberAxis();
        yAxis.setLabel("Customers");
        yAxis.setAutoRanging(true);
        yAxis.setForceZeroInRange(true);

        chart = new LineChart<>(xAxis, yAxis);
        chart.setTitle("Customer Statistics – Live & History");
        chart.setCreateSymbols(false);   // skip dots for performance
        chart.setAnimated(false);
        chart.setPrefWidth(width);
        chart.setPrefHeight(height);

        arrivedSeries.setName("▶ Arrived");
        servedSeries.setName("▶ Served");
        rejectedSeries.setName("▶ Rejected");

        //noinspection unchecked
        chart.getData().addAll(arrivedSeries, servedSeries, rejectedSeries);

        chart.setOnScroll(this::handleScroll);
        chart.setOnMousePressed(this::handleMousePressed);
        chart.setOnMouseDragged(this::handleMouseDragged);
        chart.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                xAxis.setAutoRanging(true);
                yAxis.setAutoRanging(true);
            }
        });

        getChildren().add(chart);
    }

    // ---- Public API -------------------------------------------------------

    /**
     * Adds a data point to the live (current-run) series.
     * Safe to call from any thread.
     */
    public void addDataPoint(double simTime, int arrived, int served, int rejected) {
        Platform.runLater(() -> {
            arrivedSeries.getData().add(new XYChart.Data<>(simTime, arrived));
            servedSeries.getData().add(new XYChart.Data<>(simTime, served));
            rejectedSeries.getData().add(new XYChart.Data<>(simTime, rejected));
        });
    }

    /**
     * Clears the live series and resets zoom/pan for a new simulation run.
     * Safe to call from any thread.
     */
    public void clearLive() {
        Platform.runLater(() -> {
            arrivedSeries.getData().clear();
            servedSeries.getData().clear();
            rejectedSeries.getData().clear();
            xAxis.setAutoRanging(true);
            yAxis.setAutoRanging(true);
        });
    }

    /**
     * Overlays historical DB runs on the chart.
     *
     * @param historyPoints list where each element is
     *        [weekEndMin, cumArrived, cumServed, cumRejected, runIndex (1-based)]
     */
    public void loadDbHistory(List<double[]> historyPoints) {
        Platform.runLater(() -> {
            // Remove previous history series (keep first 3: live arrived/served/rejected)
            while (chart.getData().size() > 3) {
                chart.getData().remove(3);
            }
            if (historyPoints == null || historyPoints.isEmpty()) return;

            int lastRunIdx = -1;
            XYChart.Series<Number, Number> hArrived = null;
            XYChart.Series<Number, Number> hServed  = null;
            XYChart.Series<Number, Number> hRejected = null;

            for (double[] pt : historyPoints) {
                int runIdx = (int) pt[4];
                if (runIdx != lastRunIdx) {
                    if (hArrived != null) {
                        //noinspection unchecked
                        chart.getData().addAll(hArrived, hServed, hRejected);
                    }
                    hArrived  = makeSeries("Run " + runIdx + ": Arrived");
                    hServed   = makeSeries("Run " + runIdx + ": Served");
                    hRejected = makeSeries("Run " + runIdx + ": Rejected");
                    lastRunIdx = runIdx;
                }
                hArrived.getData().add(new XYChart.Data<>(pt[0], pt[1]));
                hServed.getData().add(new XYChart.Data<>(pt[0], pt[2]));
                hRejected.getData().add(new XYChart.Data<>(pt[0], pt[3]));
            }
            if (hArrived != null) {
                //noinspection unchecked
                chart.getData().addAll(hArrived, hServed, hRejected);
            }
        });
    }

    // ---- Interaction handlers ---------------------------------------------

    private void handleScroll(ScrollEvent e) {
        if (xAxis.isAutoRanging()) {
            freezeXAxis();
        }
        double lo    = xAxis.getLowerBound();
        double hi    = xAxis.getUpperBound();
        double range = hi - lo;
        if (range <= 0) return;

        double factor = e.getDeltaY() > 0 ? 0.80 : 1.25;
        double center = lo + range / 2.0;
        double newRange = range * factor;
        xAxis.setLowerBound(center - newRange / 2.0);
        xAxis.setUpperBound(center + newRange / 2.0);
        e.consume();
    }

    private void handleMousePressed(MouseEvent e) {
        if (xAxis.isAutoRanging()) freezeXAxis();
        dragStartX            = e.getX();
        axisLowerAtDragStart  = xAxis.getLowerBound();
        axisUpperAtDragStart  = xAxis.getUpperBound();
    }

    private void handleMouseDragged(MouseEvent e) {
        double dx = e.getX() - dragStartX;
        double range = axisUpperAtDragStart - axisLowerAtDragStart;
        double plotWidth = chart.getWidth() - 90; // approximate insets
        if (plotWidth <= 0 || range <= 0) return;
        double shift = -(dx / plotWidth) * range;
        xAxis.setLowerBound(axisLowerAtDragStart + shift);
        xAxis.setUpperBound(axisUpperAtDragStart + shift);
    }

    private void freezeXAxis() {
        double lo = xAxis.getLowerBound();
        double hi = xAxis.getUpperBound();
        xAxis.setAutoRanging(false);
        xAxis.setLowerBound(lo);
        xAxis.setUpperBound(hi);
        axisLowerAtDragStart = lo;
        axisUpperAtDragStart = hi;
    }

    private static XYChart.Series<Number, Number> makeSeries(String name) {
        XYChart.Series<Number, Number> s = new XYChart.Series<>();
        s.setName(name);
        return s;
    }
}

package view;

import java.text.DecimalFormat;

import controller.Controller;
import controller.IControllerVtoM;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.stage.Stage;
import simu.framework.Trace;

/**
 * Main JavaFX application window — built programmatically (no FXML).
 * Mirrors the architecture from the example project.
 */
public class SimulatorGUI extends Application implements ISimulatorUI {

    private IControllerVtoM controller;

    // Inputs
    private TextField timeField;
    private TextField delayField;
    private TextField arrivalMeanField;
    private TextField serviceMeanField;
    private TextField precheckMeanField;
    private TextField aftercareMeanField;
    private TextField consultationMeanField;

    // Outputs
    private Label resultLabel;
    private Label enteredLabel;
    private Label leftLabel;
    private TextArea statsArea;

    // Buttons
    private Button startButton;
    private Button stopButton;
    private Button saveConfigButton;
    private Button loadConfigButton;
    private Button saveResultsButton;
    private Button loadHistoryButton;

    // Visualisation canvas
    private IVisualisation display;
    private StatsChart statsChart;

    @Override
    public void init() {
        Trace.setTraceLevel(Trace.Level.WAR);
        controller = new Controller(this);
    }

    @Override
    public void start(Stage primaryStage) {
        try {
            primaryStage.setOnCloseRequest(t -> {
                Platform.exit();
                System.exit(0);
            });
            primaryStage.setTitle("Bank Queue Simulator");

            // ---- Controls (left panel) ----
            Label simTimeLabel = new Label("Total Simulation Time (min):");
            timeField = new TextField("120");
            timeField.setPrefWidth(100);

            Label delayLabel = new Label("Animation Speed (ms/event):");
            delayField = new TextField("50");
            delayField.setPrefWidth(100);

            Label arrivalLabel = new Label("Arrival Rate (min between):");
            arrivalMeanField = new TextField("2.0");
            arrivalMeanField.setPrefWidth(100);

            Label serviceLabel = new Label("Service Speed (min/customer):");
            serviceMeanField = new TextField("5.0");
            serviceMeanField.setPrefWidth(100);

            Label precheckLabel = new Label("Precheck Speed (min/customer):");
            precheckMeanField = new TextField("1.75");
            precheckMeanField.setPrefWidth(100);

            Label aftercareLabel = new Label("Aftercare Speed (min/customer):");
            aftercareMeanField = new TextField("1.4");
            aftercareMeanField.setPrefWidth(100);

            Label consultationLabel = new Label("Consultation Speed (min/customer):");
            consultationMeanField = new TextField("6.75");
            consultationMeanField.setPrefWidth(100);

            startButton = new Button("Start");
            startButton.setMaxWidth(Double.MAX_VALUE);
            startButton.setOnAction(e -> {
                controller.startSimulation();
                startButton.setDisable(true);
                stopButton.setDisable(false);
            });

            stopButton = new Button("Stop");
            stopButton.setMaxWidth(Double.MAX_VALUE);
            stopButton.setDisable(true);
            stopButton.setOnAction(e -> {
                controller.stopSimulation();
                startButton.setDisable(false);
                stopButton.setDisable(true);
            });

            Button slowerButton = new Button("Slow Down");
            slowerButton.setMaxWidth(Double.MAX_VALUE);
            slowerButton.setOnAction(e -> {
                long delay = ((Controller) controller).increaseDelay();
                if (delay >= 0) {
                    delayField.setText(String.valueOf(delay));
                }
            });

            Button fasterButton = new Button("Speed Up");
            fasterButton.setMaxWidth(Double.MAX_VALUE);
            fasterButton.setOnAction(e -> {
                long delay = ((Controller) controller).decreaseDelay();
                if (delay >= 0) {
                    delayField.setText(String.valueOf(delay));
                }
            });

            saveConfigButton = new Button("Save Config");
            saveConfigButton.setOnAction(e -> ((Controller) controller).saveConfig());

            loadConfigButton = new Button("Load Config");
            loadConfigButton.setOnAction(e -> {
                double[] config = ((Controller) controller).loadConfig();
                if (config != null) {
                    timeField.setText(String.valueOf(config[0]));
                    delayField.setText(String.valueOf((long) config[1]));
                    arrivalMeanField.setText(String.valueOf(config[2]));
                    serviceMeanField.setText(String.valueOf(config[3]));
                    if (config.length > 4) {
                        precheckMeanField.setText(String.valueOf(config[4]));
                        aftercareMeanField.setText(String.valueOf(config[5]));
                        consultationMeanField.setText(String.valueOf(config[6]));
                    }
                }
            });

            saveResultsButton = new Button("Save Results");
            saveResultsButton.setOnAction(e -> {
                if (!statsArea.getText().isEmpty()) {
                    ((Controller) controller).saveResults(statsArea.getText());
                }
            });

            loadHistoryButton = new Button("Load History");
            loadHistoryButton.setOnAction(e -> {
                String report = ((Controller) controller).loadHistoryReport();
                statsArea.setText(report);
                statsChart.loadDbHistory(simu.framework.SimulationDatabase.getChartDataPoints());
            });

            // Load saved config if available
            double[] config = ((Controller) controller).loadConfig();
            if (config != null) {
                timeField.setText(String.valueOf(config[0]));
                delayField.setText(String.valueOf((long) config[1]));
                arrivalMeanField.setText(String.valueOf(config[2]));
                serviceMeanField.setText(String.valueOf(config[3]));
                if (config.length > 4) {
                    precheckMeanField.setText(String.valueOf(config[4]));
                    aftercareMeanField.setText(String.valueOf(config[5]));
                    consultationMeanField.setText(String.valueOf(config[6]));
                }
            }

            Label totalTimeLabel = new Label("Total sim time:");
            resultLabel = new Label("-");

            Label enteredLabel_title = new Label("Customers entered:");
            enteredLabel = new Label("-");

            Label leftLabel_title = new Label("Customers left:");
            leftLabel = new Label("-");

            statsArea = new TextArea();
            statsArea.setEditable(false);
            statsArea.setPrefHeight(180);
            statsArea.setPrefWidth(280);
            statsArea.setWrapText(true);

            GridPane grid = new GridPane();
            grid.setAlignment(Pos.TOP_LEFT);
            grid.setVgap(8);
            grid.setHgap(10);
            grid.setPadding(new Insets(15));

            int row = 0;
            Label configHeader = new Label("Configuration");
            configHeader.setFont(Font.font("Tahoma", FontWeight.BOLD, 13));
            grid.add(configHeader,      0, row++, 2, 1);
            grid.add(simTimeLabel,      0, row); grid.add(timeField,         1, row++);
            grid.add(delayLabel,        0, row); grid.add(delayField,        1, row++);
            grid.add(arrivalLabel,      0, row); grid.add(arrivalMeanField,  1, row++);
            grid.add(serviceLabel,      0, row); grid.add(serviceMeanField,  1, row++);
            grid.add(precheckLabel,     0, row); grid.add(precheckMeanField, 1, row++);
            grid.add(aftercareLabel,    0, row); grid.add(aftercareMeanField, 1, row++);
            grid.add(consultationLabel, 0, row); grid.add(consultationMeanField, 1, row++);
            grid.add(startButton,       0, row); grid.add(stopButton,        1, row++);
            grid.add(slowerButton,      0, row); grid.add(fasterButton,      1, row++);
            grid.add(saveConfigButton,  0, row); grid.add(loadConfigButton, 1, row++);
            grid.add(saveResultsButton, 0, row++, 2, 1);
            grid.add(loadHistoryButton, 0, row++, 2, 1);
            grid.add(new Separator(),   0, row++, 2, 1);
            grid.add(totalTimeLabel,    0, row); grid.add(resultLabel, 1, row++);
            grid.add(enteredLabel_title, 0, row); grid.add(enteredLabel, 1, row++);
            grid.add(leftLabel_title,    0, row); grid.add(leftLabel, 1, row++);
            Label statsHeader = new Label("Stats:");
            statsHeader.setFont(Font.font("Tahoma", FontWeight.BOLD, 13));
            grid.add(statsHeader,       0, row++, 2, 1);
            grid.add(statsArea,         0, row++, 2, 1);

            // ---- Canvas (right panel) ----
            display = new Visualisation(520, 300);
            statsChart = new StatsChart(520, 280);

            // ---- Layout ----
            VBox rightPanel = new VBox(5, (Canvas) display, statsChart);

            HBox root = new HBox(10);
            root.setPadding(new Insets(5));
            root.getChildren().addAll(grid, rightPanel);
            HBox.setHgrow(rightPanel, Priority.ALWAYS);

            Scene scene = new Scene(root);
            primaryStage.setScene(scene);
            primaryStage.setResizable(true);
            primaryStage.show();

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /* ---- ISimulatorUI ---- */

    @Override
    public double getTime() {
        return Double.parseDouble(timeField.getText());
    }

    @Override
    public long getDelay() {
        return Long.parseLong(delayField.getText());
    }

    @Override
    public double getArrivalMean() {
        return Double.parseDouble(arrivalMeanField.getText());
    }

    @Override
    public double getServiceMean() {
        return Double.parseDouble(serviceMeanField.getText());
    }

    @Override
    public double getPrecheckMean() {
        return Double.parseDouble(precheckMeanField.getText());
    }

    @Override
    public double getAftercareMean() {
        return Double.parseDouble(aftercareMeanField.getText());
    }

    @Override
    public double getConsultationMean() {
        return Double.parseDouble(consultationMeanField.getText());
    }

    @Override
    public void setEndingTime(double time) {
        DecimalFormat df = new DecimalFormat("#0.00");
        resultLabel.setText(df.format(time) + " min");
        startButton.setDisable(false);
        stopButton.setDisable(true);
    }

    @Override
    public IVisualisation getVisualisation() {
        return display;
    }

    @Override
    public StatsChart getStatsChart() {
        return statsChart;
    }

    @Override
    public void setStats(String text) {
        statsArea.setText(text);
    }

    @Override
    public void updateCustomerCounts(int entered, int left) {
        enteredLabel.setText(String.valueOf(entered));
        leftLabel.setText(String.valueOf(left));
    }

    public static void main(String[] args) {
        launch(args);
    }
}

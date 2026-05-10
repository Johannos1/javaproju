package view;

import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;

/**
 * Canvas-based visualisation of the bank simulation.
 * Draws all service points with queue lengths and served-customer counts.
 */
public class Visualisation extends Canvas implements IVisualisation {

    private final GraphicsContext gc;
    private int customerCount = 0;

    // Live data
    private int totalArrived = 0;
    private String[] pointNames = new String[0];
    private int[] queueLengths = new int[0];
    private int[] servedCounts = new int[0];

    private static final Color BG_COLOR     = Color.LIGHTGRAY;
    private static final Color IDLE_COLOR   = Color.GREEN;
    private static final Color BUSY_COLOR   = Color.RED;
    private static final Color TEXT_COLOR   = Color.BLACK;
    private static final Color ACCENT_COLOR = Color.BLUE;

    private String simTimeLabel = "Mon 09:00";
    private boolean bankOpen    = true;

    public Visualisation(int w, int h) {
        super(w, h);
        gc = this.getGraphicsContext2D();
        clearDisplay();
    }

    @Override
    public void clearDisplay() {
        gc.setFill(BG_COLOR);
        gc.fillRect(0, 0, getWidth(), getHeight());
        customerCount = 0;
        totalArrived = 0;
        pointNames = new String[0];
        queueLengths = new int[0];
        servedCounts = new int[0];
    }

    @Override
    public void newCustomer() {
        customerCount++;
        redraw();
    }

    @Override
    public void updateServicePointView(int totalArrived, String[] pointNames, int[] queueLengths, int[] servedCounts) {
        this.totalArrived = totalArrived;
        this.pointNames = pointNames;
        this.queueLengths = queueLengths;
        this.servedCounts = servedCounts;
        redraw();
    }

    @Override
    public void setDayNightStatus(String simTimeLabel, boolean bankOpen) {
        this.simTimeLabel = simTimeLabel;
        this.bankOpen     = bankOpen;
        redraw();
    }

    private void redraw() {
        double w = getWidth();
        double h = getHeight();

        // Background — darker at night / Sunday
        Color bgColor = bankOpen ? BG_COLOR : Color.color(0.18, 0.18, 0.28);
        gc.setFill(bgColor);
        gc.fillRect(0, 0, w, h);

        // Day/Night status banner
        Color bannerColor = bankOpen ? Color.DARKGREEN : Color.DARKSLATEGRAY;
        gc.setFill(bannerColor);
        gc.fillRect(0, 0, w, 26);
        gc.setFill(Color.WHITE);
        gc.setFont(Font.font("Tahoma", FontWeight.BOLD, 13));
        String statusText = bankOpen
                ? "🏦 OPEN  " + simTimeLabel
                : "🌙 CLOSED  " + simTimeLabel;
        gc.fillText(statusText, 10, 18);

        // Header
        gc.setFill(bankOpen ? ACCENT_COLOR : Color.LIGHTBLUE);
        gc.setFont(Font.font("Tahoma", FontWeight.BOLD, 14));
        gc.fillText("Bank Teller Simulation", 10, 46);

        gc.setFill(bankOpen ? TEXT_COLOR : Color.LIGHTGRAY);
        gc.setFont(Font.font("Tahoma", FontWeight.NORMAL, 12));
        gc.fillText("Total arrived: " + totalArrived, 10, 62);

        // Draw service points in rows
        int count = Math.min(pointNames.length, Math.min(queueLengths.length, servedCounts.length));
        int cols = 4;
        double laneW = (w - 20) / cols;
        double laneH = 90;

        for (int i = 0; i < count; i++) {
            int col = i % cols;
            int row = i / cols;
            double x = 10 + col * laneW;
            double y = 75 + row * laneH;

            Color boxColor = (queueLengths[i] > 0) ? BUSY_COLOR : IDLE_COLOR;

            gc.setFill(boxColor);
            gc.fillRoundRect(x + 5, y, laneW - 10, 60, 10, 10);

            gc.setFill(Color.BLACK);
            gc.setFont(Font.font("Tahoma", FontWeight.BOLD, 12));
            gc.fillText(pointNames[i], x + 10, y + 18);

            gc.setFont(Font.font("Tahoma", FontWeight.NORMAL, 11));
            gc.fillText("Queue: " + queueLengths[i], x + 10, y + 35);
            gc.fillText("Served: " + servedCounts[i], x + 10, y + 50);

            // Draw queue circles
            double circleY = y + 70;
            int maxVisible = (int) ((laneW - 10) / 14);
            int toShow = Math.min(queueLengths[i], maxVisible);
            for (int q = 0; q < toShow; q++) {
                gc.setFill(ACCENT_COLOR);
                gc.fillOval(x + 6 + q * 14, circleY, 12, 12);
            }
            if (queueLengths[i] > maxVisible) {
                gc.setFill(TEXT_COLOR);
                gc.setFont(Font.font("Tahoma", FontWeight.NORMAL, 10));
                gc.fillText("+" + (queueLengths[i] - maxVisible), x + 6 + maxVisible * 14, circleY + 12);
            }
        }

        // Footer
        gc.setFill(TEXT_COLOR);
        gc.setFont(Font.font("Tahoma", FontWeight.NORMAL, 11));
        gc.fillText("Total customer arrivals visualised: " + customerCount, 10, h - 10);
    }
}

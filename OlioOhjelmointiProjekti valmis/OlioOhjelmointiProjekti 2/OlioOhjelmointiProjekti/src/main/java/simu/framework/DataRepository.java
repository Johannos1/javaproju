package simu.framework;

import org.json.JSONObject;
import org.json.JSONException;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;

/**
 * Handles saving and loading simulation data to/from a JSON file.
 * Used for external data repository requirement.
 */
public class DataRepository {
    private static final String CONFIG_FILE = "simulation_config.json";
    private static final String RESULTS_FILE = "simulation_results.json";

    /**
     * Saves simulation parameters (config) to file.
     */
    public static void saveConfig(
            double time,
            long delay,
            double arrivalMean,
            double serviceMean,
            double precheckMean,
            double aftercareMean,
            double consultationMean
    ) {
        JSONObject config = new JSONObject();
        config.put("simulationTime", time);
        config.put("delay", delay);
        config.put("arrivalMean", arrivalMean);
        config.put("serviceMean", serviceMean);
        config.put("precheckMean", precheckMean);
        config.put("aftercareMean", aftercareMean);
        config.put("consultationMean", consultationMean);
        writeToFile(CONFIG_FILE, config.toString());
    }

    /**
     * Loads simulation parameters from file.
     * Returns array: [time, delay, arrivalMean, serviceMean]
     * Returns null if file not found or invalid.
     */
    public static double[] loadConfig() {
        try {
            String content = new String(Files.readAllBytes(Paths.get(CONFIG_FILE)));
            JSONObject config = new JSONObject(content);
            double serviceMean = config.getDouble("serviceMean");
            return new double[]{
                config.getDouble("simulationTime"),
                config.getDouble("delay"),
                config.getDouble("arrivalMean"),
                serviceMean,
                config.optDouble("precheckMean", serviceMean * 0.35),
                config.optDouble("aftercareMean", serviceMean * 0.28),
                config.optDouble("consultationMean", serviceMean * 1.35)
            };
        } catch (IOException | JSONException e) {
            Trace.out(Trace.Level.WAR, "Failed to load config: " + e.getMessage());
            return null;
        }
    }

    /**
     * Saves simulation results to file.
     */
    public static void saveResults(String resultsText) {
        JSONObject results = new JSONObject();
        results.put("results", resultsText);
        writeToFile(RESULTS_FILE, results.toString());
    }

    /**
     * Loads simulation results from file.
     * Returns the results string, or null if not found.
     */
    public static String loadResults() {
        try {
            String content = new String(Files.readAllBytes(Paths.get(RESULTS_FILE)));
            JSONObject results = new JSONObject(content);
            return results.getString("results");
        } catch (IOException | JSONException e) {
            Trace.out(Trace.Level.WAR, "Failed to load results: " + e.getMessage());
            return null;
        }
    }

    private static void writeToFile(String filename, String content) {
        try (FileWriter writer = new FileWriter(filename)) {
            writer.write(content);
            Trace.out(Trace.Level.INFO, "Saved to " + filename);
        } catch (IOException e) {
            Trace.out(Trace.Level.WAR, "Failed to save to " + filename + ": " + e.getMessage());
        }
    }
}
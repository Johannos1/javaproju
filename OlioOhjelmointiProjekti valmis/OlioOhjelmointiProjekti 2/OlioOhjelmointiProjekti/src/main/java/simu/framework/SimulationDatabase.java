package simu.framework;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * MariaDB repository for long-term simulation statistics.
 */
public class SimulationDatabase {

    private static final String DB_HOST = getSetting("SIM_DB_HOST", "localhost");
    private static final String DB_PORT = getSetting("SIM_DB_PORT", "3306");
    private static final String DB_NAME = getSetting("SIM_DB_NAME", "bank_simulator");
    private static final String DB_USER = getSetting("SIM_DB_USER", "root");
    private static final String DB_PASSWORD = getSetting("SIM_DB_PASSWORD", "");
    private static final String DB_URL = String.format(
            "jdbc:mariadb://%s:%s/%s?createDatabaseIfNotExist=true&useUnicode=true&characterEncoding=utf8",
            DB_HOST,
            DB_PORT,
            DB_NAME
    );
    private static final DateTimeFormatter DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    public static final double MINUTES_PER_WEEK = 7 * 24 * 60;

    static {
        initDatabase();
    }

    private static String getSetting(String name, String defaultValue) {
        String propertyValue = System.getProperty(name);
        if (propertyValue != null && !propertyValue.isBlank()) {
            return propertyValue;
        }

        String environmentValue = System.getenv(name);
        if (environmentValue != null && !environmentValue.isBlank()) {
            return environmentValue;
        }

        return defaultValue;
    }

    private static Connection openConnection() throws SQLException {
        return DriverManager.getConnection(DB_URL, DB_USER, DB_PASSWORD);
    }

    private static void initDatabase() {
        try (Connection conn = openConnection();
             Statement st = conn.createStatement()) {
            st.execute("""
                    CREATE TABLE IF NOT EXISTS simulation_runs (
                        id BIGINT PRIMARY KEY AUTO_INCREMENT,
                        created_at DATETIME NOT NULL,
                        simulation_id VARCHAR(64) NOT NULL DEFAULT 'legacy',
                        simulation_week INT NOT NULL DEFAULT 1,
                        week_start_min DOUBLE NOT NULL DEFAULT 0,
                        week_end_min DOUBLE NOT NULL DEFAULT 0,
                        sim_time DOUBLE NOT NULL,
                        arrived INT NOT NULL,
                        served INT NOT NULL,
                        rejected INT NOT NULL,
                        max_queue INT NOT NULL,
                        avg_wait DOUBLE NOT NULL,
                        avg_util DOUBLE NOT NULL
                    )
                    """);

            st.execute("""
                    CREATE TABLE IF NOT EXISTS teller_stats (
                        id BIGINT PRIMARY KEY AUTO_INCREMENT,
                        run_id BIGINT NOT NULL,
                        teller_index INT NOT NULL,
                        served INT NOT NULL,
                        utilisation DOUBLE NOT NULL,
                        CONSTRAINT fk_teller_run
                            FOREIGN KEY (run_id) REFERENCES simulation_runs(id)
                            ON DELETE CASCADE
                    )
                    """);

            ensureSimulationRunColumns(conn);
        } catch (SQLException e) {
            Trace.out(Trace.Level.WAR, "Failed to init DB: " + e.getMessage());
        }
    }

    private static void ensureSimulationRunColumns(Connection conn) throws SQLException {
        addColumnIfMissing(conn, "simulation_runs", "simulation_id", "VARCHAR(64) NOT NULL DEFAULT 'legacy'");
        addColumnIfMissing(conn, "simulation_runs", "simulation_week", "INT NOT NULL DEFAULT 1");
        addColumnIfMissing(conn, "simulation_runs", "week_start_min", "DOUBLE NOT NULL DEFAULT 0");
        addColumnIfMissing(conn, "simulation_runs", "week_end_min", "DOUBLE NOT NULL DEFAULT 0");

        try (Statement st = conn.createStatement()) {
            st.executeUpdate("UPDATE simulation_runs SET week_end_min = sim_time WHERE week_end_min = 0");
        }
    }

    private static void addColumnIfMissing(Connection conn, String tableName, String columnName, String definition) throws SQLException {
        if (columnExists(conn, tableName, columnName)) {
            return;
        }

        try (Statement st = conn.createStatement()) {
            st.execute("ALTER TABLE " + tableName + " ADD COLUMN " + columnName + " " + definition);
        }
    }

    private static boolean columnExists(Connection conn, String tableName, String columnName) throws SQLException {
        final String sql = """
                SELECT COUNT(*)
                FROM information_schema.columns
                WHERE table_schema = DATABASE()
                  AND table_name = ?
                  AND column_name = ?
                """;

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, tableName);
            ps.setString(2, columnName);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1) > 0;
            }
        }
    }

    public static void saveRun(
            String simulationId,
            int simulationWeek,
            double weekStartMinute,
            double weekEndMinute,
            double simTime,
            int arrived,
            int served,
            int rejected,
            int maxQueue,
            double avgWait,
            double avgUtil,
            int[] tellerServed,
            double[] tellerUtilisation
    ) {
        if (tellerServed == null || tellerUtilisation == null || tellerServed.length != tellerUtilisation.length) {
            Trace.out(Trace.Level.WAR, "Teller data invalid, run not saved");
            return;
        }

        final String insertRunSql = """
                INSERT INTO simulation_runs (
                    created_at, simulation_id, simulation_week, week_start_min, week_end_min,
                    sim_time, arrived, served, rejected, max_queue, avg_wait, avg_util
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;

        final String insertTellerSql = """
                INSERT INTO teller_stats (run_id, teller_index, served, utilisation)
                VALUES (?, ?, ?, ?)
                """;

        try (Connection conn = openConnection()) {
            conn.setAutoCommit(false);

            int runId;
            try (PreparedStatement runPs = conn.prepareStatement(insertRunSql, Statement.RETURN_GENERATED_KEYS)) {
                runPs.setString(1, LocalDateTime.now().format(DATE_TIME_FORMAT));
                runPs.setString(2, simulationId);
                runPs.setInt(3, simulationWeek);
                runPs.setDouble(4, weekStartMinute);
                runPs.setDouble(5, weekEndMinute);
                runPs.setDouble(6, simTime);
                runPs.setInt(7, arrived);
                runPs.setInt(8, served);
                runPs.setInt(9, rejected);
                runPs.setInt(10, maxQueue);
                runPs.setDouble(11, avgWait);
                runPs.setDouble(12, avgUtil);
                runPs.executeUpdate();

                try (ResultSet keys = runPs.getGeneratedKeys()) {
                    if (!keys.next()) {
                        conn.rollback();
                        Trace.out(Trace.Level.WAR, "Failed to save run: no generated key");
                        return;
                    }
                    runId = keys.getInt(1);
                }
            }

            try (PreparedStatement tellerPs = conn.prepareStatement(insertTellerSql)) {
                for (int i = 0; i < tellerServed.length; i++) {
                    tellerPs.setInt(1, runId);
                    tellerPs.setInt(2, i + 1);
                    tellerPs.setInt(3, tellerServed[i]);
                    tellerPs.setDouble(4, tellerUtilisation[i]);
                    tellerPs.addBatch();
                }
                tellerPs.executeBatch();
            }

            conn.commit();
        } catch (SQLException e) {
            Trace.out(Trace.Level.WAR, "Failed to save simulation run: " + e.getMessage());
        }
    }

    public static String getHistoryReport() {
        StringBuilder sb = new StringBuilder();
        sb.append("---- HISTORICAL STATISTICS ----\n\n");

        try (Connection conn = openConnection()) {
            String latestSimulationId = findLatestSimulationId(conn);
            if (latestSimulationId == null) {
                sb.append("No saved simulation weeks yet.\n");
                return sb.toString();
            }

            appendLatestSimulationSummary(conn, sb, latestSimulationId);
            sb.append("\n");
            appendPeriodSummary(conn, sb, "All stored weeks", "1=1");
        } catch (SQLException e) {
            Trace.out(Trace.Level.WAR, "Failed to load history report: " + e.getMessage());
            return "History unavailable (database error).";
        }

        return sb.toString();
    }

    private static String findLatestSimulationId(Connection conn) throws SQLException {
        final String sql = "SELECT simulation_id FROM simulation_runs ORDER BY id DESC LIMIT 1";
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            if (!rs.next()) {
                return null;
            }
            return rs.getString("simulation_id");
        }
    }

    private static void appendLatestSimulationSummary(Connection conn, StringBuilder sb, String simulationId) throws SQLException {
        sb.append("Latest simulation weeks:\n");

        final String weeksSql = """
                SELECT simulation_week, week_start_min, week_end_min
                FROM simulation_runs
                WHERE simulation_id = ?
                ORDER BY simulation_week
                """;

        try (PreparedStatement ps = conn.prepareStatement(weeksSql)) {
            ps.setString(1, simulationId);
            try (ResultSet rs = ps.executeQuery()) {
                boolean foundWeek = false;
                while (rs.next()) {
                    foundWeek = true;
                    int simulationWeek = rs.getInt("simulation_week");
                    double weekStart = rs.getDouble("week_start_min");
                    double weekEnd = rs.getDouble("week_end_min");
                    String title = String.format("  Week %d (%.0f - %.0f min)", simulationWeek, weekStart, weekEnd);
                    appendPeriodSummary(
                            conn,
                            sb,
                            title,
                            "simulation_id = ? AND simulation_week = ?",
                            simulationId,
                            simulationWeek
                    );
                }

                if (!foundWeek) {
                    sb.append("  No weeks stored for latest simulation.\n");
                }
            }
        }
    }

    private static void appendPeriodSummary(Connection conn, StringBuilder sb, String title, String whereClause) throws SQLException {
        appendPeriodSummary(conn, sb, title, whereClause, new Object[0]);
    }

    private static void appendPeriodSummary(Connection conn, StringBuilder sb, String title, String whereClause, Object... parameters) throws SQLException {
        final String summarySql = """
                SELECT
                    COUNT(*) AS run_count,
                    AVG(sim_time) AS avg_sim_time,
                    SUM(arrived) AS total_arrived,
                    SUM(served) AS total_served,
                    SUM(rejected) AS total_rejected,
                    AVG(avg_wait) AS avg_wait,
                    MAX(max_queue) AS peak_queue,
                    AVG(avg_util) AS avg_util
                FROM simulation_runs
                WHERE
                """ + whereClause;

        sb.append(title).append(":\n");

        try (PreparedStatement ps = conn.prepareStatement(summarySql)) {
            bindParameters(ps, parameters);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    sb.append("  No runs in this period.\n");
                    return;
                }

                int runCount = rs.getInt("run_count");
                if (runCount == 0) {
                    sb.append("  No runs in this period.\n");
                    return;
                }

                sb.append("  Runs:                 ").append(runCount).append("\n");
                sb.append(String.format("  Avg sim time:         %.2f min%n", rs.getDouble("avg_sim_time")));
                sb.append("  Total entered:        ").append(rs.getInt("total_arrived")).append("\n");
                sb.append("  Total served:         ").append(rs.getInt("total_served")).append("\n");
                sb.append("  Total rejected:       ").append(rs.getInt("total_rejected")).append("\n");
                sb.append(String.format("  Avg wait (served):    %.2f min%n", rs.getDouble("avg_wait")));
                sb.append("  Peak queue observed:  ").append(rs.getInt("peak_queue")).append("\n");
                sb.append(String.format("  Avg teller util:      %.1f%%%n", rs.getDouble("avg_util") * 100));
            }
        }

        final String tellerSql = """
                SELECT
                    ts.teller_index,
                    SUM(ts.served) AS total_served,
                    AVG(ts.utilisation) AS avg_util
                FROM teller_stats ts
                JOIN simulation_runs sr ON sr.id = ts.run_id
                WHERE
                """ + qualifyWhereClause(whereClause) + "\n" +
                "GROUP BY ts.teller_index ORDER BY ts.teller_index";

        sb.append("  Teller data:\n");
        try (PreparedStatement ps = conn.prepareStatement(tellerSql)) {
            bindParameters(ps, parameters);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    int teller = rs.getInt("teller_index");
                    int totalServed = rs.getInt("total_served");
                    double avgUtil = rs.getDouble("avg_util") * 100;
                    sb.append(String.format("    Teller %d -> served: %d, avg util: %.1f%%%n", teller, totalServed, avgUtil));
                }
            }
        }
    }

    private static String qualifyWhereClause(String whereClause) {
        return whereClause
                .replace("simulation_id", "sr.simulation_id")
                .replace("simulation_week", "sr.simulation_week")
                .replace("week_start_min", "sr.week_start_min")
                .replace("week_end_min", "sr.week_end_min")
                .replace("sim_time", "sr.sim_time")
                .replace("arrived", "sr.arrived")
                .replace("served", "sr.served")
                .replace("rejected", "sr.rejected")
                .replace("max_queue", "sr.max_queue")
                .replace("avg_wait", "sr.avg_wait")
                .replace("avg_util", "sr.avg_util")
                .replace("created_at", "sr.created_at");
    }

    private static void bindParameters(PreparedStatement ps, Object... parameters) throws SQLException {
        for (int i = 0; i < parameters.length; i++) {
            Object parameter = parameters[i];
            int parameterIndex = i + 1;
            if (parameter instanceof String value) {
                ps.setString(parameterIndex, value);
            } else if (parameter instanceof Integer value) {
                ps.setInt(parameterIndex, value);
            } else if (parameter instanceof Double value) {
                ps.setDouble(parameterIndex, value);
            } else {
                ps.setObject(parameterIndex, parameter);
            }
        }
    }

    /**
     * Returns historical chart data from the database, grouped by simulation run.
     * Each element of the returned list is a double[5]:
     *   [0] weekEndMin   – the simulated minute at the end of that week
     *   [1] cumArrived   – cumulative arrived customers up to that week (within the run)
     *   [2] cumServed    – cumulative served customers
     *   [3] cumRejected  – cumulative rejected customers
     *   [4] runIndex     – 1-based run number (ordered by first DB insertion)
     */
    public static List<double[]> getChartDataPoints() {
        List<double[]> result = new ArrayList<>();
        try (Connection conn = openConnection()) {
            // Collect ordered simulation IDs
            List<String> simIds = new ArrayList<>();
            try (Statement st = conn.createStatement();
                 ResultSet idsRs = st.executeQuery(
                         "SELECT simulation_id FROM simulation_runs " +
                         "GROUP BY simulation_id ORDER BY MIN(id)")) {
                while (idsRs.next()) {
                    simIds.add(idsRs.getString("simulation_id"));
                }
            }

            final String weekSql =
                    "SELECT week_end_min, arrived, served, rejected " +
                    "FROM simulation_runs WHERE simulation_id = ? " +
                    "ORDER BY simulation_week";

            for (int runIdx = 0; runIdx < simIds.size(); runIdx++) {
                try (PreparedStatement ps = conn.prepareStatement(weekSql)) {
                    ps.setString(1, simIds.get(runIdx));
                    try (ResultSet rs = ps.executeQuery()) {
                        int cumArrived = 0, cumServed = 0, cumRejected = 0;
                        while (rs.next()) {
                            cumArrived  += rs.getInt("arrived");
                            cumServed   += rs.getInt("served");
                            cumRejected += rs.getInt("rejected");
                            result.add(new double[]{
                                    rs.getDouble("week_end_min"),
                                    cumArrived,
                                    cumServed,
                                    cumRejected,
                                    runIdx + 1
                            });
                        }
                    }
                }
            }
        } catch (SQLException e) {
            Trace.out(Trace.Level.WAR, "Failed to load chart data: " + e.getMessage());
        }
        return result;
    }
}

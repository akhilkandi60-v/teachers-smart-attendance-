
import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.time.*;
import java.time.format.*;
import java.util.*;
import java.util.concurrent.*;

public class EduTrack {

    static final int PORT = 8080;
    static final String DB_FILE = "edutrack.db";
    static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    // ─────────────────────────────────────────────
    //  MAIN
    // ─────────────────────────────────────────────
    public static void main(String[] args) throws Exception {
        initDB();
        seedDemoData();

        HttpServer server = HttpServer.create(new InetSocketAddress(PORT), 0);

        // Route: /api/* → ApiHandler,  everything else → PageHandler
        server.createContext("/api/", new ApiHandler());
        server.createContext("/", new PageHandler());

        server.setExecutor(Executors.newFixedThreadPool(8));
        server.start();

        System.out.println("\n  EduTrack - Teacher Attendance System");
        System.out.println("  --> http://localhost:" + PORT + "\n");
    }

    // ─────────────────────────────────────────────
    //  DATABASE INIT
    // ─────────────────────────────────────────────
    static Connection getConn() throws SQLException {
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            throw new RuntimeException(e);
        }
        Connection c = DriverManager.getConnection("jdbc:sqlite:" + DB_FILE);
        try (Statement s = c.createStatement()) {
            s.execute("PRAGMA journal_mode=WAL");
        }
        return c;
    }

    static void initDB() throws Exception {
        try (Connection c = getConn(); Statement s = c.createStatement()) {
            s.execute(
                    "CREATE TABLE IF NOT EXISTS teachers ("
                    + "  id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + "  name TEXT NOT NULL,"
                    + "  employee_id TEXT UNIQUE NOT NULL,"
                    + "  department TEXT,"
                    + "  email TEXT DEFAULT '',"
                    + "  phone TEXT DEFAULT '',"
                    + "  face_encoding TEXT,"
                    + "  registered_at TEXT DEFAULT (datetime('now'))"
                    + ")"
            );
            s.execute(
                    "CREATE TABLE IF NOT EXISTS attendance ("
                    + "  id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + "  teacher_id INTEGER NOT NULL,"
                    + "  date TEXT NOT NULL,"
                    + "  check_in TEXT,"
                    + "  check_out TEXT,"
                    + "  status TEXT DEFAULT 'present',"
                    + "  UNIQUE(teacher_id, date)"
                    + ")"
            );
            s.execute(
                    "CREATE TABLE IF NOT EXISTS leaves ("
                    + "  id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + "  teacher_id INTEGER NOT NULL,"
                    + "  leave_date TEXT NOT NULL,"
                    + "  leave_type TEXT DEFAULT 'casual',"
                    + "  reason TEXT DEFAULT '',"
                    + "  approved INTEGER DEFAULT 0"
                    + ")"
            );
        }
        System.out.println("  Database ready: " + DB_FILE);
    }

    // ─────────────────────────────────────────────
    //  SEED DEMO DATA
    // ─────────────────────────────────────────────
    static void seedDemoData() throws Exception {
        try (Connection c = getConn()) {
            try (Statement stmt = c.createStatement(); ResultSet check = stmt.executeQuery("SELECT COUNT(*) FROM teachers")) {
                if (check.next() && check.getLong(1) > 0) {
                    System.out.println("  Demo data already present.");
                    return;
                }
            }

            String[][] teachers = {
                {"Dr. Anitha Rajan", "TCH001", "Mathematics", "anitha@school.edu", "+91-9876543210"},
                {"Prof. Karthik Selvam", "TCH002", "Physics", "karthik@school.edu", "+91-9876543211"},
                {"Ms. Priya Menon", "TCH003", "Chemistry", "priya@school.edu", "+91-9876543212"},
                {"Mr. Ramesh Kumar", "TCH004", "Biology", "ramesh@school.edu", "+91-9876543213"},
                {"Dr. Lakshmi Nair", "TCH005", "English", "lakshmi@school.edu", "+91-9876543214"}
            };

            PreparedStatement ins = c.prepareStatement(
                    "INSERT INTO teachers(name,employee_id,department,email,phone) VALUES(?,?,?,?,?)");
            for (String[] t : teachers) {
                ins.setString(1, t[0]);
                ins.setString(2, t[1]);
                ins.setString(3, t[2]);
                ins.setString(4, t[3]);
                ins.setString(5, t[4]);
                ins.executeUpdate();
            }

            // Fetch IDs
            List<Long> ids = new ArrayList<>();
            try (Statement stmt = c.createStatement(); ResultSet rs = stmt.executeQuery("SELECT id FROM teachers ORDER BY id")) {
                while (rs.next()) {
                    ids.add(rs.getLong(1));
                }
            }

            Random rnd = new Random(42);
            LocalDate today = LocalDate.now();
            String[] leaveTypes = {"casual", "medical", "earned"};

            PreparedStatement insAtt = c.prepareStatement(
                    "INSERT OR IGNORE INTO attendance(teacher_id,date,check_in,check_out,status) VALUES(?,?,?,?,?)");
            PreparedStatement insLeave = c.prepareStatement(
                    "INSERT INTO leaves(teacher_id,leave_date,leave_type,reason,approved) VALUES(?,?,?,?,?)");

            for (long tid : ids) {
                for (int d = 30; d >= 1; d--) {
                    LocalDate day = today.minusDays(d);
                    if (day.getDayOfWeek() == DayOfWeek.SATURDAY || day.getDayOfWeek() == DayOfWeek.SUNDAY) {
                        continue;
                    }
                    double r = rnd.nextDouble();
                    if (r < 0.83) {
                        String ci = day.atTime(8 + rnd.nextInt(2), rnd.nextInt(60)).format(DT_FMT);
                        String co = day.atTime(16 + rnd.nextInt(2), rnd.nextInt(60)).format(DT_FMT);
                        insAtt.setLong(1, tid);
                        insAtt.setString(2, day.toString());
                        insAtt.setString(3, ci);
                        insAtt.setString(4, co);
                        insAtt.setString(5, "present");
                        insAtt.executeUpdate();
                    } else if (r < 0.93) {
                        insAtt.setLong(1, tid);
                        insAtt.setString(2, day.toString());
                        insAtt.setNull(3, Types.VARCHAR);
                        insAtt.setNull(4, Types.VARCHAR);
                        insAtt.setString(5, "absent");
                        insAtt.executeUpdate();
                        insLeave.setLong(1, tid);
                        insLeave.setString(2, day.toString());
                        insLeave.setString(3, leaveTypes[rnd.nextInt(3)]);
                        insLeave.setString(4, "Personal reason");
                        insLeave.setInt(5, 1);
                        insLeave.executeUpdate();
                    }
                }
            }
            System.out.println("  Demo data seeded for " + ids.size() + " teachers.");
        }
    }

    // ─────────────────────────────────────────────
    //  HTTP HELPERS
    // ─────────────────────────────────────────────
    static void addCorsHeaders(HttpExchange x) {
        Headers h = x.getResponseHeaders();
        h.set("Access-Control-Allow-Origin", "*");
        h.set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        h.set("Access-Control-Allow-Headers", "Content-Type");
    }

    static void send(HttpExchange x, int code, String ct, byte[] body) throws IOException {
        addCorsHeaders(x);
        x.getResponseHeaders().set("Content-Type", ct);
        x.sendResponseHeaders(code, body.length);
        try (OutputStream os = x.getResponseBody()) {
            os.write(body);
        }
    }

    static void sendJson(HttpExchange x, int code, String json) throws IOException {
        send(x, code, "application/json; charset=utf-8", json.getBytes(StandardCharsets.UTF_8));
    }

    static void sendHtml(HttpExchange x, String html) throws IOException {
        send(x, 200, "text/html; charset=utf-8", html.getBytes(StandardCharsets.UTF_8));
    }

    static String readBody(HttpExchange x) throws IOException {
        return new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    }

    static Map<String, String> parseQuery(String query) {
        Map<String, String> map = new LinkedHashMap<>();
        if (query == null || query.isBlank()) {
            return map;
        }
        for (String pair : query.split("&")) {
            String[] kv = pair.split("=", 2);
            if (kv.length == 2) {
                try {
                    map.put(kv[0], URLDecoder.decode(kv[1], StandardCharsets.UTF_8));
                } catch (Exception e) {
                    map.put(kv[0], kv[1]);
                }
            } else if (kv.length == 1) {
                map.put(kv[0], "");
            }
        }
        return map;
    }

    // ─────────────────────────────────────────────
    //  JSON HELPERS
    // ─────────────────────────────────────────────
    /**
     * Escape a string value for JSON output
     */
    static String jStr(Object v) {
        if (v == null) {
            return "null";
        }
        return "\"" + v.toString()
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t")
                + "\"";
    }

    /**
     * Parse flat JSON body robustly. Handles string values and ignores huge
     * base64 blobs stored under "image".
     */
    static Map<String, String> parseJsonBody(String json) {
        Map<String, String> m = new LinkedHashMap<>();
        if (json == null || json.isBlank()) {
            return m;
        }
        json = json.trim();
        if (json.startsWith("{")) {
            json = json.substring(1);
        }
        if (json.endsWith("}")) {
            json = json.substring(0, json.length() - 1);
        }

        // State machine parser — handles quoted strings with escaped chars
        int i = 0, len = json.length();
        while (i < len) {
            // skip whitespace and commas
            while (i < len && (json.charAt(i) == ',' || json.charAt(i) == ' '
                    || json.charAt(i) == '\n' || json.charAt(i) == '\r')) {
                i++;
            }
            if (i >= len) {
                break;
            }

            // parse key
            String key = null;
            if (json.charAt(i) == '"') {
                i++;
                StringBuilder sb = new StringBuilder();
                while (i < len && json.charAt(i) != '"') {
                    if (json.charAt(i) == '\\') {
                        i++;
                    }
                    if (i < len) {
                        sb.append(json.charAt(i++));
                    }
                }
                i++; // closing quote
                key = sb.toString();
            }

            // skip colon
            while (i < len && (json.charAt(i) == ':' || json.charAt(i) == ' ')) {
                i++;
            }
            if (i >= len || key == null) {
                break;
            }

            // parse value
            String value;
            if (json.charAt(i) == '"') {
                i++;
                StringBuilder sb = new StringBuilder();
                while (i < len && json.charAt(i) != '"') {
                    if (json.charAt(i) == '\\') {
                        i++;
                    }
                    if (i < len) {
                        sb.append(json.charAt(i++));
                    }
                }
                i++; // closing quote
                value = sb.toString();
            } else {
                // number / boolean / null
                int start = i;
                while (i < len && json.charAt(i) != ',' && json.charAt(i) != '}') {
                    i++;
                }
                value = json.substring(start, i).trim();
            }

            m.put(key, value);
        }
        return m;
    }

    // ─────────────────────────────────────────────
    //  PAGE HANDLER
    // ─────────────────────────────────────────────
    static class PageHandler implements HttpHandler {

        @Override
        public void handle(HttpExchange x) throws IOException {
            String path = x.getRequestURI().getPath();
            // Don't serve HTML for /api/* paths (safety net)
            if (path.startsWith("/api/")) {
                sendJson(x, 404, "{\"error\":\"Not found\"}");
                return;
            }
            sendHtml(x, buildHtmlPage());
        }
    }

    // ─────────────────────────────────────────────
    //  API HANDLER
    // ─────────────────────────────────────────────
    static class ApiHandler implements HttpHandler {

        @Override
        public void handle(HttpExchange x) throws IOException {
            String path = x.getRequestURI().getPath();
            String method = x.getRequestMethod();
            Map<String, String> qp = parseQuery(x.getRequestURI().getQuery());

            // Handle CORS preflight
            if ("OPTIONS".equals(method)) {
                addCorsHeaders(x);
                x.sendResponseHeaders(204, -1);
                return;
            }

            try {
                if (path.equals("/api/teachers") && "GET".equals(method)) {
                    handleGetTeachers(x);
                } else if (path.equals("/api/teachers") && "POST".equals(method)) {
                    handlePostTeacher(x);
                } else if (path.equals("/api/register-face") && "POST".equals(method)) {
                    handleRegisterFace(x);
                } else if (path.equals("/api/scan-face") && "POST".equals(method)) {
                    handleScanFace(x);
                } else if (path.equals("/api/today") && "GET".equals(method)) {
                    handleToday(x);
                } else if (path.equals("/api/attendance") && "GET".equals(method)) {
                    handleAttendance(x, qp);
                } else if (path.equals("/api/stats") && "GET".equals(method)) {
                    handleStats(x, qp);
                } else if (path.equals("/api/leave") && "POST".equals(method)) {
                    handleLeave(x);
                } else {
                    sendJson(x, 404, "{\"error\":\"Endpoint not found: " + path + "\"}");
                }
            } catch (Exception e) {
                System.err.println("Error in API handler: " + e.getMessage());
                try {
                    sendJson(x, 500, "{\"error\":" + jStr(e.getMessage()) + "}");
                } catch (IOException ioe) {
                    System.err.println("Failed to send error response: " + ioe.getMessage());
                } catch (Exception e2) {
                    System.err.println("Unexpected error while sending error response: " + e2.getMessage());
                }
            }
        }

        // ── GET /api/teachers ──────────────────────────
        void handleGetTeachers(HttpExchange x) throws Exception {
            try (Connection c = getConn(); ResultSet rs = c.createStatement().executeQuery(
                    "SELECT id,name,employee_id,department,email,phone FROM teachers ORDER BY name")) {
                StringBuilder sb = new StringBuilder("[");
                boolean first = true;
                while (rs.next()) {
                    if (!first) {
                        sb.append(",");
                    }
                    sb.append("{")
                            .append("\"id\":").append(rs.getLong("id")).append(",")
                            .append("\"name\":").append(jStr(rs.getString("name"))).append(",")
                            .append("\"employee_id\":").append(jStr(rs.getString("employee_id"))).append(",")
                            .append("\"department\":").append(jStr(rs.getString("department"))).append(",")
                            .append("\"email\":").append(jStr(rs.getString("email"))).append(",")
                            .append("\"phone\":").append(jStr(rs.getString("phone")))
                            .append("}");
                    first = false;
                }
                sb.append("]");
                sendJson(x, 200, sb.toString());
            }
        }

        // ── POST /api/teachers ─────────────────────────
        void handlePostTeacher(HttpExchange x) throws Exception {
            Map<String, String> b = parseJsonBody(readBody(x));
            String name = b.getOrDefault("name", "").trim();
            String empId = b.getOrDefault("employee_id", "").trim();
            String dept = b.getOrDefault("department", "").trim();

            if (name.isEmpty() || empId.isEmpty() || dept.isEmpty()) {
                sendJson(x, 400, "{\"error\":\"name, employee_id, department are required\"}");
                return;
            }

            try (Connection c = getConn(); PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO teachers(name,employee_id,department,email,phone) VALUES(?,?,?,?,?)")) {
                ps.setString(1, name);
                ps.setString(2, empId);
                ps.setString(3, dept);
                ps.setString(4, b.getOrDefault("email", ""));
                ps.setString(5, b.getOrDefault("phone", ""));
                ps.executeUpdate();
                ResultSet rs = c.createStatement().executeQuery("SELECT last_insert_rowid()");
                long id = rs.next() ? rs.getLong(1) : 0;
                sendJson(x, 200, "{\"success\":true,\"id\":" + id + ",\"message\":\"Teacher registered successfully\"}");
            } catch (SQLException e) {
                if (e.getMessage() != null && e.getMessage().contains("UNIQUE")) {
                    sendJson(x, 409, "{\"error\":\"Employee ID already exists\"}");
                } else {
                    throw e;
                }
            }
        }

        // ── POST /api/register-face ────────────────────
        void handleRegisterFace(HttpExchange x) throws Exception {
            Map<String, String> b = parseJsonBody(readBody(x));
            String tid = b.get("teacher_id");
            String img = b.get("image");

            if (tid == null || tid.isBlank()) {
                sendJson(x, 400, "{\"error\":\"teacher_id is required\"}");
                return;
            }
            if (img == null || img.length() < 50) {
                sendJson(x, 400, "{\"error\":\"image data is required\"}");
                return;
            }

            // Simulated 128-D encoding (seed from image length for consistency)
            String encoding = simulateEncoding(img.length());

            try (Connection c = getConn(); PreparedStatement ps = c.prepareStatement(
                    "UPDATE teachers SET face_encoding=? WHERE id=?")) {
                ps.setString(1, encoding);
                ps.setLong(2, Long.parseLong(tid.trim()));
                int updated = ps.executeUpdate();
                if (updated == 0) {
                    sendJson(x, 404, "{\"error\":\"Teacher not found\"}");
                    return;
                }
            }
            sendJson(x, 200, "{\"success\":true,\"message\":\"Face enrolled for teacher ID " + tid.trim() + "\"}");
        }

        // ── POST /api/scan-face ────────────────────────
        void handleScanFace(HttpExchange x) throws Exception {
            Map<String, String> b = parseJsonBody(readBody(x));

            // Demo mode: select teacher by ID directly
            String demoId = b.get("demo_teacher_id");
            if (demoId == null || demoId.isBlank()) {
                sendJson(x, 404, "{\"error\":\"Face not recognized. Use demo_teacher_id for demo mode.\"}");
                return;
            }

            long tid;
            try {
                tid = Long.parseLong(demoId.trim());
            } catch (NumberFormatException e) {
                sendJson(x, 400, "{\"error\":\"Invalid teacher_id: " + demoId + "\"}");
                return;
            }

            String today = LocalDate.now().toString();
            String now = LocalDateTime.now().format(DT_FMT);

            try (Connection c = getConn()) {
                // Fetch teacher
                PreparedStatement pt = c.prepareStatement(
                        "SELECT id,name,employee_id,department FROM teachers WHERE id=?");
                pt.setLong(1, tid);
                ResultSet rt = pt.executeQuery();
                if (!rt.next()) {
                    sendJson(x, 404, "{\"error\":\"Teacher not found\"}");
                    return;
                }

                String tJson = "{\"id\":" + rt.getLong("id")
                        + ",\"name\":" + jStr(rt.getString("name"))
                        + ",\"employee_id\":" + jStr(rt.getString("employee_id"))
                        + ",\"department\":" + jStr(rt.getString("department")) + "}";
                String tName = rt.getString("name");

                // Check existing attendance
                PreparedStatement pa = c.prepareStatement(
                        "SELECT id, check_out FROM attendance WHERE teacher_id=? AND date=?");
                pa.setLong(1, tid);
                pa.setString(2, today);
                ResultSet ra = pa.executeQuery();

                String action;
                if (ra.next()) {
                    long attId = ra.getLong("id");
                    String co = ra.getString("check_out");
                    if (co == null || co.isBlank()) {
                        PreparedStatement pu = c.prepareStatement(
                                "UPDATE attendance SET check_out=? WHERE id=?");
                        pu.setString(1, now);
                        pu.setLong(2, attId);
                        pu.executeUpdate();
                        action = "checkout";
                    } else {
                        action = "already_done";
                    }
                } else {
                    PreparedStatement pi = c.prepareStatement(
                            "INSERT INTO attendance(teacher_id,date,check_in,status) VALUES(?,?,?,?)");
                    pi.setLong(1, tid);
                    pi.setString(2, today);
                    pi.setString(3, now);
                    pi.setString(4, "present");
                    pi.executeUpdate();
                    action = "checkin";
                }

                String msg = switch (action) {
                    case "checkin" ->
                        "Check-in recorded for " + tName;
                    case "checkout" ->
                        "Check-out recorded for " + tName;
                    default ->
                        tName + " is already fully marked today";
                };

                sendJson(x, 200,
                        "{\"success\":true,\"action\":" + jStr(action)
                        + ",\"teacher\":" + tJson
                        + ",\"time\":" + jStr(now)
                        + ",\"message\":" + jStr(msg) + "}"
                );
            }
        }

        // ── GET /api/today ─────────────────────────────
        void handleToday(HttpExchange x) throws Exception {
            String today = LocalDate.now().toString();
            try (Connection c = getConn()) {
                // Total teachers
                ResultSet tc = c.createStatement().executeQuery("SELECT COUNT(*) FROM teachers");
                long total = tc.next() ? tc.getLong(1) : 0;

                // Records for today
                ResultSet rs = c.createStatement().executeQuery(
                        "SELECT a.id,a.teacher_id,a.date,a.check_in,a.check_out,a.status,"
                        + "t.name,t.employee_id,t.department "
                        + "FROM attendance a JOIN teachers t ON a.teacher_id=t.id "
                        + "WHERE a.date='" + today + "' ORDER BY a.check_in");

                StringBuilder records = new StringBuilder("[");
                long present = 0;
                boolean first = true;
                while (rs.next()) {
                    if (!first) {
                        records.append(",");
                    }
                    String status = rs.getString("status");
                    if ("present".equals(status)) {
                        present++;
                    }
                    records.append("{")
                            .append("\"id\":").append(rs.getLong("id")).append(",")
                            .append("\"teacher_id\":").append(rs.getLong("teacher_id")).append(",")
                            .append("\"name\":").append(jStr(rs.getString("name"))).append(",")
                            .append("\"employee_id\":").append(jStr(rs.getString("employee_id"))).append(",")
                            .append("\"department\":").append(jStr(rs.getString("department"))).append(",")
                            .append("\"date\":").append(jStr(rs.getString("date"))).append(",")
                            .append("\"check_in\":").append(jStr(rs.getString("check_in"))).append(",")
                            .append("\"check_out\":").append(jStr(rs.getString("check_out"))).append(",")
                            .append("\"status\":").append(jStr(status))
                            .append("}");
                    first = false;
                }
                records.append("]");

                sendJson(x, 200,
                        "{\"date\":" + jStr(today)
                        + ",\"total_teachers\":" + total
                        + ",\"present\":" + present
                        + ",\"absent\":" + (total - present)
                        + ",\"records\":" + records + "}"
                );
            }
        }

        // ── GET /api/attendance ────────────────────────
        void handleAttendance(HttpExchange x, Map<String, String> qp) throws Exception {
            String month = qp.getOrDefault("month", YearMonth.now().toString());
            String tid = qp.get("teacher_id");

            YearMonth ym = YearMonth.parse(month);
            String from = ym.atDay(1).toString();
            String to = ym.atEndOfMonth().toString();

            String sql
                    = "SELECT a.id,a.teacher_id,a.date,a.check_in,a.check_out,a.status,"
                    + "t.name,t.employee_id,t.department "
                    + "FROM attendance a JOIN teachers t ON a.teacher_id=t.id "
                    + "WHERE a.date>='" + from + "' AND a.date<='" + to + "'";
            if (tid != null && !tid.isBlank()) {
                // validate numeric (avoid unnecessary parse result)
                boolean numeric = tid.chars().allMatch(Character::isDigit);
                if (numeric) {
                    sql += " AND a.teacher_id=" + tid;
                }
            }
            sql += " ORDER BY a.date DESC, t.name";

            try (Connection c = getConn(); ResultSet rs = c.createStatement().executeQuery(sql)) {
                StringBuilder sb = new StringBuilder("[");
                boolean first = true;
                while (rs.next()) {
                    if (!first) {
                        sb.append(",");
                    }
                    sb.append("{")
                            .append("\"id\":").append(rs.getLong("id")).append(",")
                            .append("\"teacher_id\":").append(rs.getLong("teacher_id")).append(",")
                            .append("\"name\":").append(jStr(rs.getString("name"))).append(",")
                            .append("\"employee_id\":").append(jStr(rs.getString("employee_id"))).append(",")
                            .append("\"department\":").append(jStr(rs.getString("department"))).append(",")
                            .append("\"date\":").append(jStr(rs.getString("date"))).append(",")
                            .append("\"check_in\":").append(jStr(rs.getString("check_in"))).append(",")
                            .append("\"check_out\":").append(jStr(rs.getString("check_out"))).append(",")
                            .append("\"status\":").append(jStr(rs.getString("status")))
                            .append("}");
                    first = false;
                }
                sb.append("]");
                sendJson(x, 200, sb.toString());
            }
        }

        // ── GET /api/stats ─────────────────────────────
        void handleStats(HttpExchange x, Map<String, String> qp) throws Exception {
            String month = qp.getOrDefault("month", YearMonth.now().toString());
            YearMonth ym = YearMonth.parse(month);
            LocalDate from = ym.atDay(1), to = ym.atEndOfMonth();
            int workingDays = countWorkingDays(from, to);

            String fromS = from.toString(), toS = to.toString();

            try (Connection c = getConn()) {
                ResultSet teachers = c.createStatement().executeQuery(
                        "SELECT id,name,employee_id,department FROM teachers ORDER BY name");

                StringBuilder arr = new StringBuilder();
                boolean first = true;
                while (teachers.next()) {
                    long tid = teachers.getLong("id");

                    // Present / absent counts
                    PreparedStatement pa = c.prepareStatement(
                            "SELECT status, COUNT(*) as cnt FROM attendance "
                            + "WHERE teacher_id=? AND date>=? AND date<=? GROUP BY status");
                    pa.setLong(1, tid);
                    pa.setString(2, fromS);
                    pa.setString(3, toS);
                    ResultSet ra = pa.executeQuery();
                    long present = 0, absent = 0;
                    while (ra.next()) {
                        if ("present".equals(ra.getString("status"))) {
                            present = ra.getLong("cnt");
                        } else {
                            absent = ra.getLong("cnt");
                        }
                    }

                    // Leave count
                    PreparedStatement pl = c.prepareStatement(
                            "SELECT COUNT(*) FROM leaves WHERE teacher_id=? AND leave_date>=? AND leave_date<=?");
                    pl.setLong(1, tid);
                    pl.setString(2, fromS);
                    pl.setString(3, toS);
                    ResultSet rl = pl.executeQuery();
                    long leaves = rl.next() ? rl.getLong(1) : 0;

                    double pct = workingDays > 0 ? Math.round(present * 1000.0 / workingDays) / 10.0 : 0.0;

                    if (!first) {
                        arr.append(",");
                    }
                    arr.append("{")
                            .append("\"id\":").append(tid).append(",")
                            .append("\"name\":").append(jStr(teachers.getString("name"))).append(",")
                            .append("\"employee_id\":").append(jStr(teachers.getString("employee_id"))).append(",")
                            .append("\"department\":").append(jStr(teachers.getString("department"))).append(",")
                            .append("\"present_days\":").append(present).append(",")
                            .append("\"absent_days\":").append(absent).append(",")
                            .append("\"leaves_taken\":").append(leaves).append(",")
                            .append("\"working_days\":").append(workingDays).append(",")
                            .append("\"attendance_pct\":").append(pct)
                            .append("}");
                    first = false;
                }

                sendJson(x, 200,
                        "{\"teachers\":[" + arr + "],\"working_days\":" + workingDays + "}");
            }
        }

        // ── POST /api/leave ────────────────────────────
        void handleLeave(HttpExchange x) throws Exception {
            Map<String, String> b = parseJsonBody(readBody(x));
            String tid = b.get("teacher_id");
            String leaveDate = b.get("leave_date");
            if (tid == null || tid.isBlank() || leaveDate == null || leaveDate.isBlank()) {
                sendJson(x, 400, "{\"error\":\"teacher_id and leave_date are required\"}");
                return;
            }
            String leaveType = b.getOrDefault("leave_type", "casual");
            String reason = b.getOrDefault("reason", "");

            try (Connection c = getConn()) {
                PreparedStatement pl = c.prepareStatement(
                        "INSERT INTO leaves(teacher_id,leave_date,leave_type,reason,approved) VALUES(?,?,?,?,0)");
                pl.setLong(1, Long.parseLong(tid.trim()));
                pl.setString(2, leaveDate.trim());
                pl.setString(3, leaveType);
                pl.setString(4, reason);
                pl.executeUpdate();

                PreparedStatement pa = c.prepareStatement(
                        "INSERT OR REPLACE INTO attendance(teacher_id,date,status) VALUES(?,?,'absent')");
                pa.setLong(1, Long.parseLong(tid.trim()));
                pa.setString(2, leaveDate.trim());
                pa.executeUpdate();
            }
            sendJson(x, 200, "{\"success\":true,\"message\":\"Leave recorded\"}");
        }

        // ── HELPERS ────────────────────────────────────
        int countWorkingDays(LocalDate from, LocalDate to) {
            int count = 0;
            for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
                if (d.getDayOfWeek() != DayOfWeek.SATURDAY && d.getDayOfWeek() != DayOfWeek.SUNDAY) {
                    count++;
                }
            }
            return count;
        }

        /**
         * Deterministic fake 128-D face encoding for demo
         */
        String simulateEncoding(long seed) {
            Random r = new Random(seed);
            StringBuilder sb = new StringBuilder("[");
            for (int i = 0; i < 128; i++) {
                if (i > 0) {
                    sb.append(",");
                }
                sb.append(String.format("%.5f", r.nextGaussian()));
            }
            return sb.append("]").toString();
        }
    }

    // ─────────────────────────────────────────────
    //  HTML PAGE (CSS + JS embedded)
    // ─────────────────────────────────────────────
    static String buildHtmlPage() {
        return """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                <meta charset="UTF-8"/>
                <meta name="viewport" content="width=device-width,initial-scale=1.0"/>
                <title>EduTrack - Teacher Attendance</title>
                <link rel="preconnect" href="https://fonts.googleapis.com"/>
                <link href="https://fonts.googleapis.com/css2?family=Syne:wght@400;600;700;800&family=DM+Sans:wght@300;400;500&display=swap" rel="stylesheet"/>
                """.stripIndent()
                + "<style>\n"
                + ":root{--bg:#0d0e11;--surface:#141519;--surface2:#1c1d23;--border:#2a2b33;--border2:#363740;--text:#e8e9ef;--text2:#8b8d99;--text3:#55576a;--accent:#f5a623;--accent2:#e8941a;--accent-dim:rgba(245,166,35,.12);--green:#3ecf8e;--green-dim:rgba(62,207,142,.12);--red:#f56565;--red-dim:rgba(245,101,101,.12);--blue:#63b3ed;--blue-dim:rgba(99,179,237,.12);--r:12px;--r-sm:8px;--fd:'Syne',sans-serif;--fb:'DM Sans',sans-serif;--sw:240px;--t:.2s ease}\n"
                + "*,*::before,*::after{box-sizing:border-box;margin:0;padding:0}\n"
                + "body{background:var(--bg);color:var(--text);font-family:var(--fb);font-size:14px;display:flex;min-height:100vh;line-height:1.5}\n"
                + "/* SIDEBAR */\n"
                + ".sidebar{width:var(--sw);background:var(--surface);border-right:1px solid var(--border);display:flex;flex-direction:column;position:fixed;top:0;left:0;bottom:0;z-index:100}\n"
                + ".logo{display:flex;align-items:center;gap:12px;padding:24px 20px;border-bottom:1px solid var(--border)}\n"
                + ".logo-icon{width:38px;height:38px;background:var(--accent);color:#000;font-family:var(--fd);font-weight:800;font-size:14px;display:flex;align-items:center;justify-content:center;border-radius:8px;flex-shrink:0}\n"
                + ".logo-text{font-family:var(--fd);font-weight:700;font-size:16px}.logo-sub{font-size:11px;color:var(--text3);margin-top:1px}\n"
                + ".nav{padding:16px 12px;display:flex;flex-direction:column;gap:4px;flex:1}\n"
                + ".nav-item{display:flex;align-items:center;gap:10px;padding:10px 12px;border-radius:var(--r-sm);color:var(--text2);text-decoration:none;font-family:var(--fd);font-weight:600;font-size:13px;cursor:pointer;transition:all var(--t);border:1px solid transparent}\n"
                + ".nav-item:hover{background:var(--surface2);color:var(--text)}\n"
                + ".nav-item.active{background:var(--accent-dim);color:var(--accent);border-color:rgba(245,166,35,.2)}\n"
                + ".nav-icon{font-size:16px}\n"
                + ".sidebar-footer{padding:16px 20px;border-top:1px solid var(--border)}\n"
                + ".date-badge{font-family:var(--fd);font-size:11px;color:var(--text3);font-weight:600;letter-spacing:.5px}\n"
                + "/* MAIN */\n"
                + ".main{margin-left:var(--sw);flex:1;padding:32px;min-height:100vh;max-width:calc(100vw - var(--sw))}\n"
                + ".page{display:none}.page.active{display:block;animation:fadeUp .3s ease}\n"
                + "@keyframes fadeUp{from{opacity:0;transform:translateY(10px)}to{opacity:1;transform:translateY(0)}}\n"
                + "/* HEADER */\n"
                + ".page-header{display:flex;justify-content:space-between;align-items:flex-start;margin-bottom:28px}\n"
                + "h1{font-family:var(--fd);font-size:28px;font-weight:800;letter-spacing:-.5px}\n"
                + ".subtitle{color:var(--text2);font-size:13px;margin-top:4px}\n"
                + ".header-actions{display:flex;gap:12px;align-items:center}\n"
                + "/* CARD */\n"
                + ".card{background:var(--surface);border:1px solid var(--border);border-radius:var(--r);padding:24px;margin-bottom:20px}\n"
                + ".card-header{font-family:var(--fd);font-weight:700;font-size:13px;letter-spacing:1px;text-transform:uppercase;color:var(--text3);margin-bottom:16px}\n"
                + "/* KPI */\n"
                + ".kpi-grid{display:grid;grid-template-columns:repeat(4,1fr);gap:16px;margin-bottom:24px}\n"
                + ".kpi-card{background:var(--surface);border:1px solid var(--border);border-radius:var(--r);padding:20px;position:relative;overflow:hidden;transition:border-color var(--t)}\n"
                + ".kpi-card:hover{border-color:var(--border2)}\n"
                + ".kpi-card::before{content:'';position:absolute;top:0;left:0;right:0;height:2px}\n"
                + ".kpi-card.amber::before{background:var(--accent)}.kpi-card.green::before{background:var(--green)}.kpi-card.red::before{background:var(--red)}.kpi-card.blue::before{background:var(--blue)}\n"
                + ".kpi-label{font-size:11px;font-family:var(--fd);font-weight:700;letter-spacing:1px;text-transform:uppercase;color:var(--text3);margin-bottom:10px}\n"
                + ".kpi-value{font-family:var(--fd);font-size:38px;font-weight:800;line-height:1;margin-bottom:6px}\n"
                + ".kpi-card.amber .kpi-value{color:var(--accent)}.kpi-card.green .kpi-value{color:var(--green)}.kpi-card.red .kpi-value{color:var(--red)}.kpi-card.blue .kpi-value{color:var(--blue)}\n"
                + ".kpi-sub{font-size:12px;color:var(--text3)}\n"
                + "/* GRID */\n"
                + ".grid-2{display:grid;grid-template-columns:1fr 1fr;gap:20px}\n"
                + "/* TODAY LIST */\n"
                + ".today-list{display:flex;flex-direction:column;gap:10px;max-height:360px;overflow-y:auto}\n"
                + ".today-item{display:flex;align-items:center;gap:12px;padding:12px;background:var(--surface2);border-radius:var(--r-sm);border:1px solid var(--border)}\n"
                + ".today-avatar{width:36px;height:36px;border-radius:50%;background:var(--accent-dim);color:var(--accent);font-family:var(--fd);font-weight:700;font-size:13px;display:flex;align-items:center;justify-content:center;flex-shrink:0}\n"
                + ".today-name{font-weight:500;font-size:13px}.today-dept{font-size:11px;color:var(--text3)}.today-time{margin-left:auto;font-size:11px;color:var(--text2);font-family:var(--fd)}\n"
                + "/* PILLS */\n"
                + ".status-pill{padding:3px 10px;border-radius:20px;font-size:11px;font-weight:600;font-family:var(--fd);text-transform:uppercase;letter-spacing:.5px;white-space:nowrap}\n"
                + ".pill-present{background:var(--green-dim);color:var(--green)}.pill-absent{background:var(--red-dim);color:var(--red)}\n"
                + "/* BAR CHART */\n"
                + ".bar-chart{display:flex;gap:4px;align-items:flex-end;height:180px}\n"
                + ".bar-wrap{display:flex;flex-direction:column;align-items:center;gap:4px;flex:1;min-width:0}\n"
                + ".bar-fill{width:100%;border-radius:4px 4px 0 0;background:var(--accent);min-height:4px;transition:height .6s ease;position:relative;cursor:pointer}\n"
                + ".bar-fill:hover::after{content:attr(data-tip);position:absolute;top:-30px;left:50%;transform:translateX(-50%);background:var(--surface2);color:var(--text);padding:3px 8px;border-radius:4px;font-size:11px;white-space:nowrap;border:1px solid var(--border);pointer-events:none;z-index:10}\n"
                + ".bar-label{font-size:9px;color:var(--text3);font-family:var(--fd);font-weight:700;text-align:center}\n"
                + "/* SCANNER */\n"
                + ".scanner-layout{display:grid;grid-template-columns:1fr 1fr;gap:20px}\n"
                + ".scanner-card{display:flex;flex-direction:column;gap:16px}\n"
                + ".cam-frame{position:relative;aspect-ratio:4/3;background:#000;border-radius:var(--r-sm);overflow:hidden}\n"
                + ".cam-frame video{width:100%;height:100%;object-fit:cover;display:none}\n"
                + ".cam-placeholder{position:absolute;inset:0;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:8px;color:var(--text3);font-size:13px;background:var(--surface2)}\n"
                + ".cam-icon{font-size:48px;color:var(--border2)}\n"
                + ".scan-overlay{position:absolute;inset:0;display:none;flex-direction:column;align-items:center;justify-content:center}\n"
                + ".scan-box{width:200px;height:200px;position:relative}\n"
                + ".corner{position:absolute;width:24px;height:24px;border-color:var(--accent);border-style:solid}\n"
                + ".tl{top:0;left:0;border-width:3px 0 0 3px;border-radius:4px 0 0 0}.tr{top:0;right:0;border-width:3px 3px 0 0;border-radius:0 4px 0 0}\n"
                + ".bl{bottom:0;left:0;border-width:0 0 3px 3px;border-radius:0 0 0 4px}.br{bottom:0;right:0;border-width:0 3px 3px 0;border-radius:0 0 4px 0}\n"
                + ".scan-line{position:absolute;left:0;right:0;height:2px;background:linear-gradient(90deg,transparent,var(--accent),transparent);animation:scanAnim 2s linear infinite}\n"
                + "@keyframes scanAnim{0%{top:0}50%{top:100%}100%{top:0}}\n"
                + ".scan-status{position:absolute;bottom:12px;background:rgba(0,0,0,.75);color:var(--text);padding:6px 16px;border-radius:20px;font-size:12px;font-family:var(--fd);font-weight:600;letter-spacing:.5px}\n"
                + ".scanner-controls{display:flex;gap:8px;flex-wrap:wrap}\n"
                + ".demo-section{border-top:1px solid var(--border);padding-top:16px;display:flex;flex-direction:column;gap:10px}\n"
                + ".demo-label{font-size:11px;color:var(--text3);text-align:center;font-family:var(--fd);font-weight:700;letter-spacing:.5px}\n"
                + ".scan-result-area{min-height:180px;border:1px solid var(--border);border-radius:var(--r-sm);display:flex;align-items:center;justify-content:center;padding:20px;margin-bottom:16px;background:var(--surface2)}\n"
                + ".result-empty{text-align:center;color:var(--text3)}.result-icon{font-size:40px;margin-bottom:8px;color:var(--border2)}\n"
                + ".result-success,.result-error{text-align:center;width:100%}\n"
                + ".result-big-icon{font-size:52px;margin-bottom:12px}.result-name{font-family:var(--fd);font-weight:700;font-size:20px;margin-bottom:4px}\n"
                + ".result-dept{color:var(--text2);font-size:13px;margin-bottom:10px}.result-action{font-family:var(--fd);font-size:12px;font-weight:700;letter-spacing:1px;text-transform:uppercase;margin-bottom:4px}\n"
                + ".result-time{font-family:var(--fd);font-size:24px;font-weight:800}\n"
                + ".result-success .result-time{color:var(--green)}.result-error .result-time{color:var(--red);font-size:16px;margin-top:8px}\n"
                + ".today-scan-list{display:flex;flex-direction:column;gap:8px;max-height:260px;overflow-y:auto}\n"
                + ".scan-entry{display:flex;justify-content:space-between;align-items:center;padding:10px 12px;background:var(--surface2);border-radius:var(--r-sm);border:1px solid var(--border);font-size:13px}\n"
                + ".scan-entry-name{font-weight:500}.scan-entry-times{font-size:11px;color:var(--text2);margin-top:2px}\n"
                + "/* TEACHER CARDS */\n"
                + ".teacher-grid{display:grid;grid-template-columns:repeat(3,1fr);gap:16px}\n"
                + ".teacher-card{background:var(--surface);border:1px solid var(--border);border-radius:var(--r);padding:20px;transition:border-color var(--t),transform var(--t)}\n"
                + ".teacher-card:hover{border-color:var(--accent);transform:translateY(-2px)}\n"
                + ".tc-top{display:flex;align-items:center;gap:12px;margin-bottom:16px}\n"
                + ".tc-avatar{width:46px;height:46px;border-radius:50%;background:var(--accent-dim);border:2px solid rgba(245,166,35,.3);color:var(--accent);font-family:var(--fd);font-weight:800;font-size:16px;display:flex;align-items:center;justify-content:center;flex-shrink:0}\n"
                + ".tc-name{font-family:var(--fd);font-weight:700;font-size:15px}.tc-dept{font-size:12px;color:var(--text3);margin-top:2px}.tc-id{font-size:11px;color:var(--text3);font-family:var(--fd);font-weight:600;margin-top:2px}\n"
                + ".tc-stats{display:grid;grid-template-columns:1fr 1fr 1fr;gap:8px}\n"
                + ".tc-stat{background:var(--surface2);border-radius:6px;padding:10px 8px;text-align:center;border:1px solid var(--border)}\n"
                + ".tc-stat-val{font-family:var(--fd);font-weight:800;font-size:20px;line-height:1;margin-bottom:3px}\n"
                + ".tc-stat-val.present{color:var(--green)}.tc-stat-val.absent{color:var(--red)}.tc-stat-val.pct{color:var(--accent)}\n"
                + ".tc-stat-label{font-size:9px;font-family:var(--fd);font-weight:700;letter-spacing:.8px;text-transform:uppercase;color:var(--text3)}\n"
                + ".tc-leaves-bar{margin-top:12px;display:flex;align-items:center;gap:8px;font-size:11px;color:var(--text2)}\n"
                + ".tc-leaves-bar b{font-family:var(--fd);font-weight:700;color:var(--blue)}\n"
                + ".progress-bar{flex:1;height:4px;background:var(--surface2);border-radius:2px;overflow:hidden}\n"
                + ".progress-fill{height:100%;border-radius:2px;background:var(--accent);transition:width .6s ease}\n"
                + ".progress-fill.leaves{background:var(--blue)}\n"
                + "/* TABLE */\n"
                + ".table-wrap{overflow-x:auto}\n"
                + ".data-table{width:100%;border-collapse:collapse}\n"
                + ".data-table th{font-family:var(--fd);font-size:11px;font-weight:700;letter-spacing:1px;text-transform:uppercase;color:var(--text3);padding:10px 14px;border-bottom:1px solid var(--border);text-align:left;white-space:nowrap}\n"
                + ".data-table td{padding:12px 14px;border-bottom:1px solid var(--border);font-size:13px}\n"
                + ".data-table tr:hover td{background:var(--surface2)}.data-table tr:last-child td{border-bottom:none}\n"
                + "/* FORMS */\n"
                + ".form-grid{display:grid;grid-template-columns:1fr 1fr;gap:16px;margin-bottom:20px}\n"
                + ".form-group{display:flex;flex-direction:column;gap:6px}\n"
                + ".form-group label{font-family:var(--fd);font-size:11px;font-weight:700;letter-spacing:.8px;text-transform:uppercase;color:var(--text3)}\n"
                + ".input-field,.select-field{background:var(--surface2);border:1px solid var(--border);border-radius:var(--r-sm);padding:10px 14px;color:var(--text);font-family:var(--fb);font-size:13px;outline:none;transition:border-color var(--t);width:100%}\n"
                + ".input-field:focus,.select-field:focus{border-color:var(--accent)}\n"
                + ".month-picker{background:var(--surface2);border:1px solid var(--border);border-radius:var(--r-sm);padding:8px 12px;color:var(--text);font-family:var(--fd);font-size:12px;font-weight:600;outline:none;cursor:pointer}\n"
                + ".month-picker:focus{border-color:var(--accent)}\n"
                + "/* BUTTONS */\n"
                + ".btn{display:inline-flex;align-items:center;gap:6px;padding:9px 18px;border-radius:var(--r-sm);font-family:var(--fd);font-weight:700;font-size:12px;letter-spacing:.5px;cursor:pointer;border:none;transition:all var(--t);text-transform:uppercase}\n"
                + ".btn-primary{background:var(--accent);color:#000}.btn-primary:hover{background:var(--accent2)}\n"
                + ".btn-green{background:var(--green-dim);color:var(--green);border:1px solid rgba(62,207,142,.3)}.btn-green:hover{background:rgba(62,207,142,.2)}.btn-green:disabled{opacity:.4;cursor:not-allowed}\n"
                + ".btn-ghost{background:var(--surface2);color:var(--text2);border:1px solid var(--border)}.btn-ghost:hover{background:var(--border2);color:var(--text)}\n"
                + ".btn-blue{background:var(--blue-dim);color:var(--blue);border:1px solid rgba(99,179,237,.3)}.btn-blue:hover{background:rgba(99,179,237,.2)}\n"
                + "/* ENROLL CAM */\n"
                + ".enroll-cam{position:relative;aspect-ratio:4/3;background:#000;border-radius:var(--r-sm);overflow:hidden;margin-bottom:12px}\n"
                + ".enroll-cam video{width:100%;height:100%;object-fit:cover;display:none}\n"
                + ".enroll-placeholder{position:absolute;inset:0;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:8px;background:var(--surface2);color:var(--text3);font-size:13px}\n"
                + "/* MSG BOX */\n"
                + ".msg-box{margin-top:12px;padding:12px 16px;border-radius:var(--r-sm);font-size:13px;font-family:var(--fd);font-weight:600}\n"
                + ".msg-box.success{background:var(--green-dim);color:var(--green);border:1px solid rgba(62,207,142,.2)}.msg-box.error{background:var(--red-dim);color:var(--red);border:1px solid rgba(245,101,101,.2)}\n"
                + "/* TOAST */\n"
                + ".toast{position:fixed;bottom:28px;right:28px;background:var(--surface);border:1px solid var(--accent);color:var(--text);padding:14px 20px;border-radius:var(--r-sm);font-family:var(--fd);font-weight:600;font-size:13px;z-index:9999;opacity:0;transform:translateY(10px);transition:all .3s ease;pointer-events:none;max-width:320px;box-shadow:0 4px 24px rgba(0,0,0,.4)}\n"
                + ".toast.show{opacity:1;transform:translateY(0)}.toast.error{border-color:var(--red)}.toast.success{border-color:var(--green)}\n"
                + "/* EMPTY */\n"
                + ".empty{text-align:center;padding:32px 20px;color:var(--text3)}.empty-icon{font-size:36px;margin-bottom:8px}\n"
                + "/* SCROLLBAR */\n"
                + "::-webkit-scrollbar{width:6px;height:6px}::-webkit-scrollbar-track{background:var(--surface)}::-webkit-scrollbar-thumb{background:var(--border2);border-radius:3px}::-webkit-scrollbar-thumb:hover{background:var(--text3)}\n"
                + "/* RESPONSIVE */\n"
                + "@media(max-width:1280px){.kpi-grid{grid-template-columns:repeat(2,1fr)}.teacher-grid{grid-template-columns:repeat(2,1fr)}}\n"
                + "@media(max-width:960px){.scanner-layout,.grid-2{grid-template-columns:1fr}.teacher-grid{grid-template-columns:1fr}.form-grid{grid-template-columns:1fr}.main{padding:20px}}\n"
                + "</style>\n"
                + "</head>\n"
                + "<body>\n"
                + "<aside class=\"sidebar\">\n"
                + "  <div class=\"logo\">\n"
                + "    <div class=\"logo-icon\">ET</div>\n"
                + "    <div><div class=\"logo-text\">EduTrack</div><div class=\"logo-sub\">Attendance System</div></div>\n"
                + "  </div>\n"
                + "  <nav class=\"nav\">\n"
                + "    <a class=\"nav-item active\" onclick=\"showPage('dashboard',this)\"><span class=\"nav-icon\">&#9672;</span> Dashboard</a>\n"
                + "    <a class=\"nav-item\" onclick=\"showPage('scanner',this)\"><span class=\"nav-icon\">&#8857;</span> Face Scanner</a>\n"
                + "    <a class=\"nav-item\" onclick=\"showPage('teachers',this)\"><span class=\"nav-icon\">&#9673;</span> Teachers</a>\n"
                + "    <a class=\"nav-item\" onclick=\"showPage('reports',this)\"><span class=\"nav-icon\">&#9643;</span> Reports</a>\n"
                + "    <a class=\"nav-item\" onclick=\"showPage('register',this)\"><span class=\"nav-icon\">&#8853;</span> Register</a>\n"
                + "  </nav>\n"
                + "  <div class=\"sidebar-footer\"><div class=\"date-badge\" id=\"liveClock\"></div></div>\n"
                + "</aside>\n"
                + "<main class=\"main\">\n"
                + "\n"
                + "<!-- DASHBOARD -->\n"
                + "<section id=\"page-dashboard\" class=\"page active\">\n"
                + "  <header class=\"page-header\">\n"
                + "    <div><h1>Dashboard</h1><p class=\"subtitle\" id=\"todayDate\"></p></div>\n"
                + "    <div class=\"header-actions\"><select id=\"dashMonth\" class=\"month-picker\" onchange=\"loadDashboard()\"></select></div>\n"
                + "  </header>\n"
                + "  <div class=\"kpi-grid\" id=\"kpiGrid\"></div>\n"
                + "  <div class=\"grid-2\">\n"
                + "    <div class=\"card\"><div class=\"card-header\">Today's Attendance</div><div id=\"todayList\" class=\"today-list\"></div></div>\n"
                + "    <div class=\"card\"><div class=\"card-header\">Monthly Overview</div><div id=\"monthChart\" class=\"bar-chart\"></div></div>\n"
                + "  </div>\n"
                + "</section>\n"
                + "\n"
                + "<!-- FACE SCANNER -->\n"
                + "<section id=\"page-scanner\" class=\"page\">\n"
                + "  <header class=\"page-header\"><div><h1>Face Scanner</h1><p class=\"subtitle\">Scan face to mark check-in / check-out</p></div></header>\n"
                + "  <div class=\"scanner-layout\">\n"
                + "    <div class=\"card scanner-card\">\n"
                + "      <div class=\"cam-frame\">\n"
                + "        <video id=\"video\" autoplay playsinline></video>\n"
                + "        <canvas id=\"canvas\" style=\"display:none\"></canvas>\n"
                + "        <div class=\"scan-overlay\" id=\"scanOverlay\">\n"
                + "          <div class=\"scan-box\">\n"
                + "            <div class=\"corner tl\"></div><div class=\"corner tr\"></div>\n"
                + "            <div class=\"corner bl\"></div><div class=\"corner br\"></div>\n"
                + "            <div class=\"scan-line\"></div>\n"
                + "          </div>\n"
                + "          <div class=\"scan-status\" id=\"scanStatus\">Position face in frame</div>\n"
                + "        </div>\n"
                + "        <div class=\"cam-placeholder\" id=\"camPlaceholder\"><div class=\"cam-icon\">&#8857;</div><p>Camera inactive</p></div>\n"
                + "      </div>\n"
                + "      <div class=\"scanner-controls\">\n"
                + "        <button class=\"btn btn-primary\" onclick=\"startCamera()\">&#9654; Start Camera</button>\n"
                + "        <button class=\"btn btn-green\" onclick=\"captureAndScan()\" id=\"scanBtn\" disabled>&#8857; Scan Face</button>\n"
                + "        <button class=\"btn btn-ghost\" onclick=\"stopCamera()\">&#9632; Stop</button>\n"
                + "      </div>\n"
                + "      <div class=\"demo-section\">\n"
                + "        <div class=\"demo-label\">&#8212; Demo Mode (no camera needed) &#8212;</div>\n"
                + "        <select id=\"demoTeacher\" class=\"select-field\"><option value=\"\">Select teacher to simulate scan&hellip;</option></select>\n"
                + "        <button class=\"btn btn-blue\" onclick=\"demoScan()\">&#8857; Demo Scan</button>\n"
                + "      </div>\n"
                + "    </div>\n"
                + "    <div class=\"card\">\n"
                + "      <div class=\"card-header\">Scan Result</div>\n"
                + "      <div id=\"scanResult\" class=\"scan-result-area\"><div class=\"result-empty\"><div class=\"result-icon\">&#8857;</div><div>Awaiting scan&hellip;</div></div></div>\n"
                + "      <div class=\"card-header\" style=\"margin-top:1.5rem\">Today's Scans</div>\n"
                + "      <div id=\"todayScanList\" class=\"today-scan-list\"></div>\n"
                + "    </div>\n"
                + "  </div>\n"
                + "</section>\n"
                + "\n"
                + "<!-- TEACHERS -->\n"
                + "<section id=\"page-teachers\" class=\"page\">\n"
                + "  <header class=\"page-header\">\n"
                + "    <div><h1>Teachers</h1><p class=\"subtitle\">Monthly attendance summary per teacher</p></div>\n"
                + "    <div class=\"header-actions\"><select id=\"teacherMonth\" class=\"month-picker\" onchange=\"loadTeacherStats()\"></select></div>\n"
                + "  </header>\n"
                + "  <div id=\"teacherGrid\" class=\"teacher-grid\"></div>\n"
                + "</section>\n"
                + "\n"
                + "<!-- REPORTS -->\n"
                + "<section id=\"page-reports\" class=\"page\">\n"
                + "  <header class=\"page-header\">\n"
                + "    <div><h1>Reports</h1><p class=\"subtitle\">Full attendance log with working days &amp; leaves</p></div>\n"
                + "    <div class=\"header-actions\">\n"
                + "      <select id=\"reportTeacher\" class=\"select-field\" onchange=\"loadReport()\" style=\"min-width:180px\"></select>\n"
                + "      <select id=\"reportMonth\" class=\"month-picker\" onchange=\"loadReport()\"></select>\n"
                + "    </div>\n"
                + "  </header>\n"
                + "  <div class=\"card\"><div class=\"table-wrap\"><table class=\"data-table\">\n"
                + "    <thead><tr><th>Date</th><th>Teacher</th><th>Dept</th><th>Check In</th><th>Check Out</th><th>Duration</th><th>Status</th></tr></thead>\n"
                + "    <tbody id=\"reportBody\"></tbody>\n"
                + "  </table></div></div>\n"
                + "</section>\n"
                + "\n"
                + "<!-- REGISTER -->\n"
                + "<section id=\"page-register\" class=\"page\">\n"
                + "  <header class=\"page-header\"><div><h1>Register Teacher</h1><p class=\"subtitle\">Add staff and enroll face</p></div></header>\n"
                + "  <div class=\"grid-2\">\n"
                + "    <div class=\"card\">\n"
                + "      <div class=\"card-header\">Teacher Information</div>\n"
                + "      <div class=\"form-grid\">\n"
                + "        <div class=\"form-group\"><label>Full Name <span style=\"color:var(--accent)\">*</span></label><input type=\"text\" id=\"regName\" class=\"input-field\" placeholder=\"Dr. Anitha Rajan\"/></div>\n"
                + "        <div class=\"form-group\"><label>Employee ID <span style=\"color:var(--accent)\">*</span></label><input type=\"text\" id=\"regEmpId\" class=\"input-field\" placeholder=\"TCH006\"/></div>\n"
                + "        <div class=\"form-group\"><label>Department <span style=\"color:var(--accent)\">*</span></label>\n"
                + "          <select id=\"regDept\" class=\"select-field\"><option value=\"\">&#8212; Select &#8212;</option>\n"
                + "            <option>Mathematics</option><option>Physics</option><option>Chemistry</option><option>Biology</option>\n"
                + "            <option>English</option><option>History</option><option>Computer Science</option><option>Physical Education</option><option>Tamil</option><option>Commerce</option>\n"
                + "          </select></div>\n"
                + "        <div class=\"form-group\"><label>Email</label><input type=\"email\" id=\"regEmail\" class=\"input-field\" placeholder=\"teacher@school.edu\"/></div>\n"
                + "        <div class=\"form-group\"><label>Phone</label><input type=\"tel\" id=\"regPhone\" class=\"input-field\" placeholder=\"+91-9876543210\"/></div>\n"
                + "      </div>\n"
                + "      <button class=\"btn btn-primary\" onclick=\"registerTeacher()\">&#8853; Register Teacher</button>\n"
                + "      <div id=\"regMsg\" class=\"msg-box\" style=\"display:none\"></div>\n"
                + "    </div>\n"
                + "    <div class=\"card\">\n"
                + "      <div class=\"card-header\">Face Enrollment</div>\n"
                + "      <div class=\"form-group\" style=\"margin-bottom:14px\"><label>Select Teacher</label><select id=\"enrollTeacher\" class=\"select-field\"></select></div>\n"
                + "      <div class=\"enroll-cam\">\n"
                + "        <video id=\"enrollVideo\" autoplay playsinline></video>\n"
                + "        <canvas id=\"enrollCanvas\" style=\"display:none\"></canvas>\n"
                + "        <div class=\"enroll-placeholder\" id=\"enrollPlaceholder\"><div class=\"cam-icon\">&#9673;</div><p>Camera off</p></div>\n"
                + "      </div>\n"
                + "      <div class=\"scanner-controls\">\n"
                + "        <button class=\"btn btn-primary\" onclick=\"startEnrollCamera()\">&#9654; Start Camera</button>\n"
                + "        <button class=\"btn btn-green\" onclick=\"captureEnrollFace()\" id=\"enrollBtn\" disabled>&#9673; Capture Face</button>\n"
                + "      </div>\n"
                + "      <div id=\"enrollMsg\" class=\"msg-box\" style=\"display:none\"></div>\n"
                + "    </div>\n"
                + "  </div>\n"
                + "</section>\n"
                + "\n"
                + "</main>\n"
                + "<div id=\"toast\" class=\"toast\"></div>\n"
                + "\n"
                + "<script>\n"
                + "/* ──────────────────────────────────────────\n"
                + "   EduTrack Frontend JS  —  fully fixed\n"
                + "────────────────────────────────────────── */\n"
                + "\n"
                + "// ── UTILITIES ────────────────────────────\n"
                + "function toast(msg, type) {\n"
                + "  var el = document.getElementById('toast');\n"
                + "  el.textContent = msg;\n"
                + "  el.className = 'toast ' + (type||'') + ' show';\n"
                + "  clearTimeout(el._t);\n"
                + "  el._t = setTimeout(function(){ el.classList.remove('show'); }, 3400);\n"
                + "}\n"
                + "\n"
                + "function initials(name) {\n"
                + "  return name.split(' ').map(function(w){ return w[0]||''; }).slice(0,2).join('').toUpperCase();\n"
                + "}\n"
                + "\n"
                + "function fmtTime(str) {\n"
                + "  if (!str || str === 'null') return '\\u2014';\n"
                + "  // handles both 'YYYY-MM-DD HH:mm:ss' and ISO strings\n"
                + "  var d = new Date(str.replace(' ', 'T'));\n"
                + "  if (isNaN(d)) return str;\n"
                + "  var h = d.getHours(), m = d.getMinutes();\n"
                + "  var ampm = h >= 12 ? 'PM' : 'AM';\n"
                + "  h = h % 12 || 12;\n"
                + "  return h + ':' + (m < 10 ? '0'+m : m) + ' ' + ampm;\n"
                + "}\n"
                + "\n"
                + "function fmtDuration(ci, co) {\n"
                + "  if (!ci || !co || ci === 'null' || co === 'null') return '\\u2014';\n"
                + "  var a = new Date(ci.replace(' ','T')), b = new Date(co.replace(' ','T'));\n"
                + "  if (isNaN(a) || isNaN(b)) return '\\u2014';\n"
                + "  var diff = (b - a) / 60000;\n"
                + "  if (diff <= 0) return '\\u2014';\n"
                + "  return Math.floor(diff/60) + 'h ' + Math.floor(diff%60) + 'm';\n"
                + "}\n"
                + "\n"
                + "function esc(s) {\n"
                + "  var d = document.createElement('div'); d.textContent = s; return d.innerHTML;\n"
                + "}\n"
                + "\n"
                + "function monthOptions() {\n"
                + "  var now = new Date(), months = [];\n"
                + "  for (var i = 5; i >= 0; i--) {\n"
                + "    var d = new Date(now.getFullYear(), now.getMonth()-i, 1);\n"
                + "    var val = d.getFullYear() + '-' + String(d.getMonth()+1).padStart(2,'0');\n"
                + "    var label = d.toLocaleDateString('en-IN', {month:'long', year:'numeric'});\n"
                + "    months.push({val:val, label:label});\n"
                + "  }\n"
                + "  return months;\n"
                + "}\n"
                + "\n"
                + "function populateMonthPicker(id) {\n"
                + "  var sel = document.getElementById(id);\n"
                + "  if (!sel) return;\n"
                + "  var now = new Date();\n"
                + "  var curVal = now.getFullYear() + '-' + String(now.getMonth()+1).padStart(2,'0');\n"
                + "  sel.innerHTML = monthOptions().map(function(o){\n"
                + "    return '<option value=\"'+o.val+'\"'+(o.val===curVal?' selected':'')+'>'+o.label+'</option>';\n"
                + "  }).join('');\n"
                + "}\n"
                + "\n"
                + "async function fetchJSON(url) {\n"
                + "  var r = await fetch(url);\n"
                + "  if (!r.ok) { var t = await r.text(); throw new Error(t); }\n"
                + "  return r.json();\n"
                + "}\n"
                + "\n"
                + "async function postJSON(url, body) {\n"
                + "  var r = await fetch(url, {\n"
                + "    method: 'POST',\n"
                + "    headers: {'Content-Type':'application/json'},\n"
                + "    body: JSON.stringify(body)\n"
                + "  });\n"
                + "  return r.json();\n"
                + "}\n"
                + "\n"
                + "// ── NAVIGATION ───────────────────────────\n"
                + "function showPage(name, el) {\n"
                + "  document.querySelectorAll('.page').forEach(function(p){ p.classList.remove('active'); });\n"
                + "  document.querySelectorAll('.nav-item').forEach(function(n){ n.classList.remove('active'); });\n"
                + "  document.getElementById('page-'+name).classList.add('active');\n"
                + "  if (el) el.classList.add('active');\n"
                + "  var loaders = {dashboard:loadDashboard, scanner:loadScannerPage, teachers:loadTeacherStats, reports:initReports};\n"
                + "  if (loaders[name]) loaders[name]();\n"
                + "}\n"
                + "\n"
                + "// ── CLOCK ─────────────────────────────────\n"
                + "function updateClock() {\n"
                + "  var el = document.getElementById('liveClock');\n"
                + "  if (el) el.textContent = new Date().toLocaleString('en-IN',{weekday:'short',day:'numeric',month:'short',hour:'2-digit',minute:'2-digit'});\n"
                + "}\n"
                + "\n"
                + "// ── DASHBOARD ────────────────────────────\n"
                + "async function loadDashboard() {\n"
                + "  var month = (document.getElementById('dashMonth')||{}).value || new Date().toISOString().slice(0,7);\n"
                + "  document.getElementById('todayDate').textContent = new Date().toLocaleDateString('en-IN',{weekday:'long',day:'numeric',month:'long',year:'numeric'});\n"
                + "  try {\n"
                + "    var stats = await fetchJSON('/api/stats?month='+month);\n"
                + "    var today = await fetchJSON('/api/today');\n"
                + "    renderKPIs(stats, today);\n"
                + "    renderTodayList(today.records||[]);\n"
                + "    renderBarChart(stats.teachers||[]);\n"
                + "  } catch(e) { console.error('Dashboard error:', e); }\n"
                + "}\n"
                + "\n"
                + "function renderKPIs(stats, today) {\n"
                + "  var ts = stats.teachers||[];\n"
                + "  var totalLeaves = ts.reduce(function(s,t){ return s+(t.leaves_taken||0); }, 0);\n"
                + "  var avgPct = ts.length ? (ts.reduce(function(s,t){ return s+(t.attendance_pct||0); },0)/ts.length).toFixed(1) : '0.0';\n"
                + "  document.getElementById('kpiGrid').innerHTML =\n"
                + "    '<div class=\"kpi-card amber\"><div class=\"kpi-label\">Working Days</div><div class=\"kpi-value\">'+(stats.working_days||0)+'</div><div class=\"kpi-sub\">This month</div></div>'+\n"
                + "    '<div class=\"kpi-card green\"><div class=\"kpi-label\">Present Today</div><div class=\"kpi-value\">'+(today.present||0)+'</div><div class=\"kpi-sub\">of '+(today.total_teachers||0)+' teachers</div></div>'+\n"
                + "    '<div class=\"kpi-card red\"><div class=\"kpi-label\">Leaves Taken</div><div class=\"kpi-value\">'+totalLeaves+'</div><div class=\"kpi-sub\">Total this month</div></div>'+\n"
                + "    '<div class=\"kpi-card blue\"><div class=\"kpi-label\">Avg Attendance</div><div class=\"kpi-value\">'+avgPct+'%</div><div class=\"kpi-sub\">All teachers</div></div>';\n"
                + "}\n"
                + "\n"
                + "function renderTodayList(records) {\n"
                + "  var el = document.getElementById('todayList');\n"
                + "  if (!records.length) { el.innerHTML = '<div class=\"empty\"><div class=\"empty-icon\">&#128203;</div><div>No records for today yet</div></div>'; return; }\n"
                + "  el.innerHTML = records.map(function(r) {\n"
                + "    return '<div class=\"today-item\">'+\n"
                + "      '<div class=\"today-avatar\">'+initials(r.name)+'</div>'+\n"
                + "      '<div><div class=\"today-name\">'+esc(r.name)+'</div><div class=\"today-dept\">'+esc(r.department)+'</div></div>'+\n"
                + "      '<div class=\"today-time\">'+fmtTime(r.check_in)+'</div>'+\n"
                + "      '<span class=\"status-pill pill-'+r.status+'\">'+r.status+'</span>'+\n"
                + "    '</div>';\n"
                + "  }).join('');\n"
                + "}\n"
                + "\n"
                + "function renderBarChart(teachers) {\n"
                + "  var el = document.getElementById('monthChart');\n"
                + "  if (!teachers.length) { el.innerHTML = ''; return; }\n"
                + "  el.innerHTML = teachers.map(function(t) {\n"
                + "    var h = Math.max(4, ((t.attendance_pct||0)/100)*150);\n"
                + "    return '<div class=\"bar-wrap\"><div class=\"bar-fill\" style=\"height:'+h+'px\" data-tip=\"'+t.attendance_pct+'% present\"></div><div class=\"bar-label\">'+initials(t.name)+'</div></div>';\n"
                + "  }).join('');\n"
                + "}\n"
                + "\n"
                + "// ── SCANNER ──────────────────────────────\n"
                + "var videoStream = null;\n"
                + "\n"
                + "async function loadScannerPage() {\n"
                + "  await refreshScanToday();\n"
                + "  try {\n"
                + "    var teachers = await fetchJSON('/api/teachers');\n"
                + "    var sel = document.getElementById('demoTeacher');\n"
                + "    sel.innerHTML = '<option value=\"\">Select teacher to simulate scan&hellip;</option>' +\n"
                + "      teachers.map(function(t){ return '<option value=\"'+t.id+'\">'+esc(t.name)+' ('+t.employee_id+')</option>'; }).join('');\n"
                + "  } catch(e) { console.error(e); }\n"
                + "}\n"
                + "\n"
                + "async function startCamera() {\n"
                + "  try {\n"
                + "    videoStream = await navigator.mediaDevices.getUserMedia({video:true});\n"
                + "    var v = document.getElementById('video');\n"
                + "    v.srcObject = videoStream; v.style.display = 'block';\n"
                + "    document.getElementById('camPlaceholder').style.display = 'none';\n"
                + "    document.getElementById('scanOverlay').style.display = 'flex';\n"
                + "    document.getElementById('scanBtn').disabled = false;\n"
                + "    toast('Camera started', 'success');\n"
                + "  } catch(e) { toast('Camera access denied. Use Demo Mode below.', 'error'); }\n"
                + "}\n"
                + "\n"
                + "function stopCamera() {\n"
                + "  if (videoStream) { videoStream.getTracks().forEach(function(t){ t.stop(); }); videoStream = null; }\n"
                + "  var v = document.getElementById('video'); v.style.display='none'; v.srcObject=null;\n"
                + "  document.getElementById('camPlaceholder').style.display = 'flex';\n"
                + "  document.getElementById('scanOverlay').style.display = 'none';\n"
                + "  document.getElementById('scanBtn').disabled = true;\n"
                + "}\n"
                + "\n"
                + "async function captureAndScan() {\n"
                + "  var v=document.getElementById('video'), c=document.getElementById('canvas');\n"
                + "  c.width=v.videoWidth; c.height=v.videoHeight;\n"
                + "  c.getContext('2d').drawImage(v,0,0);\n"
                + "  document.getElementById('scanStatus').textContent='Processing...';\n"
                + "  try { handleScanResult(await postJSON('/api/scan-face', {image: c.toDataURL('image/jpeg',0.85)})); }\n"
                + "  catch(e) { showScanError('Scan failed. Use Demo Mode.'); }\n"
                + "}\n"
                + "\n"
                + "async function demoScan() {\n"
                + "  var tid = document.getElementById('demoTeacher').value;\n"
                + "  if (!tid) { toast('Please select a teacher first', 'error'); return; }\n"
                + "  try {\n"
                + "    var res = await postJSON('/api/scan-face', {demo_teacher_id: parseInt(tid)});\n"
                + "    handleScanResult(res);\n"
                + "  } catch(e) { showScanError('Demo scan failed: '+e.message); }\n"
                + "}\n"
                + "\n"
                + "function handleScanResult(res) {\n"
                + "  if (!res || !res.success) { showScanError((res&&res.error)||'Unknown error'); return; }\n"
                + "  var a=res.action, t=res.teacher||{};\n"
                + "  var emoji  = a==='checkin'?'\\u2705': a==='checkout'?'\\uD83D\\uDEAA':'\\u2139\\uFE0F';\n"
                + "  var label  = a==='checkin'?'Check-In Recorded': a==='checkout'?'Check-Out Recorded':'Already Marked Today';\n"
                + "  var color  = a==='checkin'?'var(--green)': a==='checkout'?'var(--blue)':'var(--accent)';\n"
                + "  document.getElementById('scanResult').innerHTML =\n"
                + "    '<div class=\"result-success\">'+\n"
                + "    '<div class=\"result-big-icon\">'+emoji+'</div>'+\n"
                + "    '<div class=\"result-name\">'+esc(t.name||'')+'</div>'+\n"
                + "    '<div class=\"result-dept\">'+esc(t.department||'')+' &nbsp;&middot;&nbsp; '+esc(t.employee_id||'')+'</div>'+\n"
                + "    '<div class=\"result-action\" style=\"color:'+color+'\">'+label+'</div>'+\n"
                + "    '<div class=\"result-time\" style=\"color:'+color+'\">'+fmtTime(res.time)+'</div>'+\n"
                + "    '</div>';\n"
                + "  toast(res.message||'Done', 'success');\n"
                + "  refreshScanToday();\n"
                + "}\n"
                + "\n"
                + "function showScanError(msg) {\n"
                + "  document.getElementById('scanResult').innerHTML =\n"
                + "    '<div class=\"result-error\"><div class=\"result-big-icon\">&#10060;</div><div class=\"result-time\">'+esc(msg)+'</div></div>';\n"
                + "  toast(msg, 'error');\n"
                + "}\n"
                + "\n"
                + "async function refreshScanToday() {\n"
                + "  try {\n"
                + "    var data = await fetchJSON('/api/today');\n"
                + "    var el = document.getElementById('todayScanList');\n"
                + "    if (!data.records||!data.records.length) {\n"
                + "      el.innerHTML='<div class=\"empty\"><div>No scans recorded today yet</div></div>'; return;\n"
                + "    }\n"
                + "    el.innerHTML = data.records.map(function(r){\n"
                + "      return '<div class=\"scan-entry\">'+\n"
                + "        '<div><div class=\"scan-entry-name\">'+esc(r.name)+'</div><div class=\"scan-entry-times\">'+esc(r.department)+'</div></div>'+\n"
                + "        '<div style=\"text-align:right\"><span class=\"status-pill pill-'+r.status+'\">'+r.status+'</span>'+\n"
                + "        '<div class=\"scan-entry-times\">In: '+fmtTime(r.check_in)+' &middot; Out: '+fmtTime(r.check_out)+'</div></div>'+\n"
                + "      '</div>';\n"
                + "    }).join('');\n"
                + "  } catch(e) { console.error('refreshScanToday:', e); }\n"
                + "}\n"
                + "\n"
                + "// ── TEACHERS PAGE ────────────────────────\n"
                + "async function loadTeacherStats() {\n"
                + "  var month = (document.getElementById('teacherMonth')||{}).value || new Date().toISOString().slice(0,7);\n"
                + "  try {\n"
                + "    var data = await fetchJSON('/api/stats?month='+month);\n"
                + "    var ts = data.teachers||[];\n"
                + "    document.getElementById('teacherGrid').innerHTML = ts.length ? ts.map(function(t){\n"
                + "      var pct = t.attendance_pct||0;\n"
                + "      var leaveW = Math.min(100, ((t.leaves_taken||0)/((t.working_days||1)))*100).toFixed(0);\n"
                + "      return '<div class=\"teacher-card\">'+\n"
                + "        '<div class=\"tc-top\"><div class=\"tc-avatar\">'+initials(t.name)+'</div>'+\n"
                + "        '<div><div class=\"tc-name\">'+esc(t.name)+'</div><div class=\"tc-dept\">'+esc(t.department)+'</div><div class=\"tc-id\">'+t.employee_id+'</div></div></div>'+\n"
                + "        '<div class=\"tc-stats\">'+\n"
                + "        '<div class=\"tc-stat\"><div class=\"tc-stat-val present\">'+t.present_days+'</div><div class=\"tc-stat-label\">Present</div></div>'+\n"
                + "        '<div class=\"tc-stat\"><div class=\"tc-stat-val absent\">'+t.absent_days+'</div><div class=\"tc-stat-label\">Absent</div></div>'+\n"
                + "        '<div class=\"tc-stat\"><div class=\"tc-stat-val pct\">'+pct+'%</div><div class=\"tc-stat-label\">Rate</div></div>'+\n"
                + "        '</div>'+\n"
                + "        '<div style=\"margin-top:12px\">'+\n"
                + "        '<div style=\"display:flex;justify-content:space-between;font-size:11px;color:var(--text3);margin-bottom:5px\">'+\n"
                + "        '<span style=\"font-family:var(--fd);font-weight:700;text-transform:uppercase;letter-spacing:.5px\">Attendance</span><span>'+pct+'%</span></div>'+\n"
                + "        '<div class=\"progress-bar\"><div class=\"progress-fill\" style=\"width:'+pct+'%\"></div></div></div>'+\n"
                + "        '<div class=\"tc-leaves-bar\"><b>'+t.leaves_taken+'</b> leaves &nbsp;&middot;&nbsp; '+t.working_days+' working days'+\n"
                + "        '<div class=\"progress-bar\" style=\"max-width:80px\"><div class=\"progress-fill leaves\" style=\"width:'+leaveW+'%\"></div></div></div>'+\n"
                + "      '</div>';\n"
                + "    }).join('') :\n"
                + "    '<div class=\"empty\"><div class=\"empty-icon\">&#128105;&#8205;&#127979;</div><div>No teacher data available</div></div>';\n"
                + "  } catch(e) { console.error('loadTeacherStats:', e); }\n"
                + "}\n"
                + "\n"
                + "// ── REPORTS ──────────────────────────────\n"
                + "async function initReports() {\n"
                + "  try {\n"
                + "    var teachers = await fetchJSON('/api/teachers');\n"
                + "    var sel = document.getElementById('reportTeacher');\n"
                + "    sel.innerHTML = '<option value=\"\">All Teachers</option>' +\n"
                + "      teachers.map(function(t){ return '<option value=\"'+t.id+'\">'+esc(t.name)+'</option>'; }).join('');\n"
                + "    loadReport();\n"
                + "  } catch(e) { console.error(e); }\n"
                + "}\n"
                + "\n"
                + "async function loadReport() {\n"
                + "  var tid   = (document.getElementById('reportTeacher')||{}).value||'';\n"
                + "  var month = (document.getElementById('reportMonth')||{}).value||new Date().toISOString().slice(0,7);\n"
                + "  try {\n"
                + "    var url = '/api/attendance?month='+month+(tid?'&teacher_id='+tid:'');\n"
                + "    var rows = await fetchJSON(url);\n"
                + "    document.getElementById('reportBody').innerHTML = rows.length ? rows.map(function(r){\n"
                + "      return '<tr>'+\n"
                + "        '<td style=\"font-family:var(--fd);font-weight:600\">'+r.date+'</td>'+\n"
                + "        '<td>'+esc(r.name)+'</td>'+\n"
                + "        '<td>'+esc(r.department)+'</td>'+\n"
                + "        '<td>'+fmtTime(r.check_in)+'</td>'+\n"
                + "        '<td>'+fmtTime(r.check_out)+'</td>'+\n"
                + "        '<td>'+fmtDuration(r.check_in,r.check_out)+'</td>'+\n"
                + "        '<td><span class=\"status-pill pill-'+r.status+'\">'+r.status+'</span></td>'+\n"
                + "      '</tr>';\n"
                + "    }).join('') :\n"
                + "    '<tr><td colspan=\"7\" style=\"text-align:center;color:var(--text3);padding:32px\">No records found for this period</td></tr>';\n"
                + "  } catch(e) { console.error('loadReport:', e); }\n"
                + "}\n"
                + "\n"
                + "// ── REGISTER ─────────────────────────────\n"
                + "async function registerTeacher() {\n"
                + "  var body = {\n"
                + "    name:        document.getElementById('regName').value.trim(),\n"
                + "    employee_id: document.getElementById('regEmpId').value.trim(),\n"
                + "    department:  document.getElementById('regDept').value,\n"
                + "    email:       document.getElementById('regEmail').value.trim(),\n"
                + "    phone:       document.getElementById('regPhone').value.trim()\n"
                + "  };\n"
                + "  if (!body.name||!body.employee_id||!body.department) {\n"
                + "    showMsg('regMsg','Please fill in all required fields (*)','error'); return;\n"
                + "  }\n"
                + "  try {\n"
                + "    var res = await postJSON('/api/teachers', body);\n"
                + "    if (res.success) {\n"
                + "      showMsg('regMsg','\\u2705 '+body.name+' registered successfully!','success');\n"
                + "      toast('Teacher registered!','success');\n"
                + "      ['regName','regEmpId','regEmail','regPhone'].forEach(function(id){ document.getElementById(id).value=''; });\n"
                + "      document.getElementById('regDept').value='';\n"
                + "      loadEnrollDropdown();\n"
                + "    } else {\n"
                + "      showMsg('regMsg', res.error||'Registration failed', 'error');\n"
                + "    }\n"
                + "  } catch(e) { showMsg('regMsg','Error: '+e.message,'error'); }\n"
                + "}\n"
                + "\n"
                + "function showMsg(id, msg, type) {\n"
                + "  var el = document.getElementById(id);\n"
                + "  el.textContent = msg; el.className = 'msg-box '+type; el.style.display='block';\n"
                + "  setTimeout(function(){ el.style.display='none'; }, 5000);\n"
                + "}\n"
                + "\n"
                + "// ── FACE ENROLLMENT ──────────────────────\n"
                + "var enrollStream = null;\n"
                + "\n"
                + "async function loadEnrollDropdown() {\n"
                + "  try {\n"
                + "    var teachers = await fetchJSON('/api/teachers');\n"
                + "    var sel = document.getElementById('enrollTeacher');\n"
                + "    sel.innerHTML = '<option value=\"\">&#8212; Select teacher &#8212;</option>' +\n"
                + "      teachers.map(function(t){ return '<option value=\"'+t.id+'\">'+esc(t.name)+' ('+t.employee_id+')</option>'; }).join('');\n"
                + "  } catch(e) { console.error(e); }\n"
                + "}\n"
                + "\n"
                + "async function startEnrollCamera() {\n"
                + "  try {\n"
                + "    enrollStream = await navigator.mediaDevices.getUserMedia({video:true});\n"
                + "    var v = document.getElementById('enrollVideo');\n"
                + "    v.srcObject = enrollStream; v.style.display='block';\n"
                + "    document.getElementById('enrollPlaceholder').style.display='none';\n"
                + "    document.getElementById('enrollBtn').disabled = false;\n"
                + "    toast('Enrollment camera started','success');\n"
                + "  } catch(e) { toast('Camera access denied','error'); }\n"
                + "}\n"
                + "\n"
                + "async function captureEnrollFace() {\n"
                + "  var tid = document.getElementById('enrollTeacher').value;\n"
                + "  if (!tid) { toast('Select a teacher first','error'); return; }\n"
                + "  var v=document.getElementById('enrollVideo'), c=document.getElementById('enrollCanvas');\n"
                + "  c.width=v.videoWidth; c.height=v.videoHeight;\n"
                + "  c.getContext('2d').drawImage(v,0,0);\n"
                + "  try {\n"
                + "    var res = await postJSON('/api/register-face', {teacher_id: parseInt(tid), image: c.toDataURL('image/jpeg',0.85)});\n"
                + "    showMsg('enrollMsg', res.success?'\\u2705 '+res.message:'\\u274C '+res.error, res.success?'success':'error');\n"
                + "    if (res.success) toast('Face enrolled successfully!','success');\n"
                + "  } catch(e) { showMsg('enrollMsg','Error: '+e.message,'error'); }\n"
                + "}\n"
                + "\n"
                + "// ── INIT ──────────────────────────────────\n"
                + "document.addEventListener('DOMContentLoaded', function() {\n"
                + "  ['dashMonth','teacherMonth','reportMonth'].forEach(populateMonthPicker);\n"
                + "  updateClock();\n"
                + "  setInterval(updateClock, 30000);\n"
                + "  loadDashboard();\n"
                + "  loadEnrollDropdown();\n"
                + "});\n"
                + "</script>\n"
                + "</body>\n"
                + "</html>\n";
    }
}

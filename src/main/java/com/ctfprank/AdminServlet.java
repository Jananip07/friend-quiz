package com.ctfprank;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * Authenticated admin API for the 10-question friend edition.
 */
@WebServlet(urlPatterns = {
        "/api/admin/submissions",
        "/api/admin/submissions/*"
})
public class AdminServlet extends HttpServlet {

    private static final String COUNT_ALL_SQL =
            "SELECT COUNT(*) FROM quiz_submissions";

    private static final String SELECT_COLS = """
            SELECT id, participant_name,
                   favourite_person, secret_talent, irritating_person,
                   biggest_dream, invisible_day, dumbest_lie,
                   first_message_bored, biggest_excuse, never_tell_parents,
                   knows_all_secrets, submitted_at
            FROM quiz_submissions
            """;

    private static final String SELECT_ALL_SQL =
            SELECT_COLS + " ORDER BY submitted_at DESC, id DESC";

    private static final String SELECT_BY_NAME_SQL =
            SELECT_COLS + " WHERE participant_name LIKE ? ESCAPE '\\\\' ORDER BY submitted_at DESC, id DESC";

    private static final String SELECT_BY_ID_SQL =
            SELECT_COLS + " WHERE id = ?";

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setContentType("application/json; charset=UTF-8");

        if (!AdminAuthServlet.isAdminConfigured()) {
            resp.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
            resp.getWriter().write(JsonUtil.errorJson(
                    "Admin credentials are not configured. Set CTF_ADMIN_USER and CTF_ADMIN_PASSWORD."));
            return;
        }

        String adminUser = AdminAuthServlet.getAuthenticatedUser(req);
        if (adminUser == null) {
            resp.setHeader("WWW-Authenticate", "Basic realm=\"CTF Admin\"");
            resp.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            resp.getWriter().write(JsonUtil.errorJson("Admin authentication required."));
            return;
        }

        if (!Database.isConfigured()) {
            resp.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
            resp.getWriter().write(JsonUtil.errorJson(
                    "Database is not configured. Set CTF_DB_PASSWORD and restart Tomcat."));
            return;
        }

        String pathInfo = req.getPathInfo();
        if (pathInfo != null && !pathInfo.isEmpty() && !"/".equals(pathInfo)) {
            handleSingleSubmission(pathInfo, resp);
            return;
        }

        String rawQuery = req.getParameter("q");
        String search = rawQuery == null ? "" : rawQuery.trim();
        if (search.length() > 120) {
            search = search.substring(0, 120);
        }

        try (Connection conn = Database.getConnection()) {
            long totalCount = countAll(conn);
            List<String> jsonRows = new ArrayList<>();

            String sql = search.isEmpty() ? SELECT_ALL_SQL : SELECT_BY_NAME_SQL;
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                if (!search.isEmpty()) {
                    ps.setString(1, "%" + escapeLike(search) + "%");
                }
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        jsonRows.add(Submission.fromResultSet(rs).toJson());
                    }
                }
            }

            resp.setStatus(HttpServletResponse.SC_OK);
            String body = "{"
                    + "\"adminUser\":" + JsonUtil.quote(adminUser) + ","
                    + "\"totalCount\":" + totalCount + ","
                    + "\"filteredCount\":" + jsonRows.size() + ","
                    + "\"search\":" + JsonUtil.quote(search) + ","
                    + "\"submissions\":" + JsonUtil.rawArray(jsonRows)
                    + "}";
            resp.getWriter().write(body);
        } catch (SQLException e) {
            System.err.println("[CTF-DB-ERROR] SELECT list failed (SQLState=" + e.getSQLState()
                    + ", ErrorCode=" + e.getErrorCode() + "): " + e.getMessage());
            e.printStackTrace(System.err);
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            resp.getWriter().write(JsonUtil.errorJson("Unable to retrieve submissions from MySQL."));
        }
    }

    private void handleSingleSubmission(String pathInfo, HttpServletResponse resp) throws IOException {
        String idText = pathInfo.startsWith("/") ? pathInfo.substring(1) : pathInfo;
        long id;
        try {
            id = Long.parseLong(idText);
            if (id <= 0) {
                throw new NumberFormatException("ID must be positive");
            }
        } catch (NumberFormatException e) {
            resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            resp.getWriter().write(JsonUtil.errorJson("Invalid submission ID."));
            return;
        }

        try (Connection conn = Database.getConnection();
             PreparedStatement ps = conn.prepareStatement(SELECT_BY_ID_SQL)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                    resp.getWriter().write(JsonUtil.errorJson("Submission not found."));
                    return;
                }
                resp.setStatus(HttpServletResponse.SC_OK);
                resp.getWriter().write(Submission.fromResultSet(rs).toJson());
            }
        } catch (SQLException e) {
            System.err.println("[CTF-DB-ERROR] SELECT #" + id + " failed (SQLState=" + e.getSQLState()
                    + ", ErrorCode=" + e.getErrorCode() + "): " + e.getMessage());
            e.printStackTrace(System.err);
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            resp.getWriter().write(JsonUtil.errorJson("Unable to retrieve submission from MySQL."));
        }
    }

    private static long countAll(Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(COUNT_ALL_SQL);
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getLong(1) : 0L;
        }
    }

    private static String escapeLike(String input) {
        return input
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}

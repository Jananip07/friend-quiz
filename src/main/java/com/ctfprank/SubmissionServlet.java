package com.ctfprank;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/**
 * Handles saving 10-question quiz submissions permanently to MySQL / TiDB Cloud.
 * Endpoint: POST /api/submissions
 */
@WebServlet("/api/submissions")
public class SubmissionServlet extends HttpServlet {

    private static final int MAX_BODY_BYTES = 48 * 1024;
    private static final int MAX_NAME_LEN = 120;
    private static final int MAX_SHORT_LEN = 500;
    private static final int MAX_LONG_LEN = 1000;

    private static final String INSERT_SQL = """
            INSERT INTO quiz_submissions (
                participant_name,
                favourite_person,
                secret_talent,
                irritating_person,
                biggest_dream,
                invisible_day,
                dumbest_lie,
                first_message_bored,
                biggest_excuse,
                never_tell_parents,
                knows_all_secrets
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

    private static final String SELECT_TIMESTAMP_SQL =
            "SELECT submitted_at FROM quiz_submissions WHERE id = ?";

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setContentType("application/json; charset=UTF-8");

        String body;
        try {
            body = readBody(req);
        } catch (PayloadTooLargeException e) {
            writeError(resp, HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE, e.getMessage());
            return;
        }

        Map<String, Object> payload;
        try {
            payload = JsonUtil.parseObject(body);
        } catch (IllegalArgumentException e) {
            writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid JSON request body: " + e.getMessage());
            return;
        }

        if (!Boolean.TRUE.equals(payload.get("consent"))) {
            writeError(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Consent is required before saving answers to the database.");
            return;
        }

        String participantName;
        String favouritePerson;
        String secretTalent;
        String irritatingPerson;
        String biggestDream;
        String invisibleDay;
        String dumbestLie;
        String firstMessageBored;
        String biggestExcuse;
        String neverTellParents;
        String knowsAllSecrets;

        try {
            participantName = requireText(payload, "participantName", "Participant name", MAX_NAME_LEN);
            favouritePerson = requireText(payload, "favouritePerson", "Favourite person", MAX_SHORT_LEN);
            secretTalent = requireText(payload, "secretTalent", "Secret talent", MAX_SHORT_LEN);
            irritatingPerson = requireText(payload, "irritatingPerson", "Irritating person", MAX_SHORT_LEN);
            biggestDream = requireText(payload, "biggestDream", "Biggest dream", MAX_LONG_LEN);
            invisibleDay = requireText(payload, "invisibleDay", "Invisible day answer", MAX_LONG_LEN);
            dumbestLie = requireText(payload, "dumbestLie", "Dumbest lie", MAX_LONG_LEN);
            firstMessageBored = requireText(payload, "firstMessageBored", "First person you message", MAX_SHORT_LEN);
            biggestExcuse = requireText(payload, "biggestExcuse", "Biggest excuse", MAX_LONG_LEN);
            neverTellParents = requireText(payload, "neverTellParents", "Thing never told to parents", MAX_LONG_LEN);
            knowsAllSecrets = requireText(payload, "knowsAllSecrets", "Who knows all your secrets", MAX_SHORT_LEN);
        } catch (IllegalArgumentException e) {
            writeError(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
            return;
        }

        if (!Database.isConfigured()) {
            System.err.println("[CTF-DB-ERROR] CTF_DB_PASSWORD is not configured; refusing submission.");
            writeError(resp, HttpServletResponse.SC_SERVICE_UNAVAILABLE,
                    "Database is not configured on the server. Set CTF_DB_PASSWORD and restart Tomcat.");
            return;
        }

        try (Connection conn = Database.getConnection()) {
            long generatedId;
            try (PreparedStatement ps = conn.prepareStatement(INSERT_SQL, Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, participantName);
                ps.setString(2, favouritePerson);
                ps.setString(3, secretTalent);
                ps.setString(4, irritatingPerson);
                ps.setString(5, biggestDream);
                ps.setString(6, invisibleDay);
                ps.setString(7, dumbestLie);
                ps.setString(8, firstMessageBored);
                ps.setString(9, biggestExcuse);
                ps.setString(10, neverTellParents);
                ps.setString(11, knowsAllSecrets);

                int rows = ps.executeUpdate();
                if (rows != 1) {
                    throw new SQLException("Expected 1 inserted row, got " + rows);
                }

                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new SQLException("MySQL did not return a generated submission ID.");
                    }
                    generatedId = keys.getLong(1);
                }
            }

            String submittedAt = "";
            try (PreparedStatement tsStmt = conn.prepareStatement(SELECT_TIMESTAMP_SQL)) {
                tsStmt.setLong(1, generatedId);
                try (ResultSet rs = tsStmt.executeQuery()) {
                    if (rs.next()) {
                        Timestamp ts = rs.getTimestamp("submitted_at");
                        if (ts != null) {
                            submittedAt = ts.toInstant()
                                    .atOffset(ZoneOffset.UTC)
                                    .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
                        }
                    }
                }
            }

            resp.setStatus(HttpServletResponse.SC_CREATED);
            String responseJson = "{"
                    + "\"id\":" + generatedId + ","
                    + "\"participantName\":" + JsonUtil.quote(participantName) + ","
                    + "\"submittedAt\":" + JsonUtil.quote(submittedAt) + ","
                    + "\"message\":" + JsonUtil.quote("Submission saved successfully.")
                    + "}";
            resp.getWriter().write(responseJson);
        } catch (SQLException e) {
            System.err.println("[CTF-DB-ERROR] INSERT failed (SQLState=" + e.getSQLState()
                    + ", ErrorCode=" + e.getErrorCode() + "): " + e.getMessage());
            e.printStackTrace(System.err);
            writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Unable to save your answers to the database right now. Please try again.");
        }
    }

    private static String readBody(HttpServletRequest req) throws IOException {
        int contentLength = req.getContentLength();
        if (contentLength > MAX_BODY_BYTES) {
            throw new PayloadTooLargeException("Request body exceeds maximum allowed size.");
        }

        StringBuilder sb = new StringBuilder(Math.max(contentLength, 256));
        char[] buffer = new char[1024];
        int totalBytes = 0;

        try (BufferedReader reader = req.getReader()) {
            int read;
            while ((read = reader.read(buffer)) != -1) {
                sb.append(buffer, 0, read);
                totalBytes += new String(buffer, 0, read).getBytes(StandardCharsets.UTF_8).length;
                if (totalBytes > MAX_BODY_BYTES) {
                    throw new PayloadTooLargeException("Request body exceeds maximum allowed size.");
                }
            }
        }
        return sb.toString();
    }

    private static String requireText(Map<String, Object> payload, String key, String label, int maxChars) {
        Object raw = payload.get(key);
        if (!(raw instanceof String str)) {
            throw new IllegalArgumentException(label + " is required.");
        }
        String trimmed = str.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException(label + " cannot be empty.");
        }
        int codePoints = trimmed.codePointCount(0, trimmed.length());
        if (codePoints > maxChars) {
            throw new IllegalArgumentException(label + " must be " + maxChars + " characters or fewer.");
        }
        return trimmed;
    }

    private static void writeError(HttpServletResponse resp, int status, String message) throws IOException {
        resp.setStatus(status);
        resp.getWriter().write(JsonUtil.errorJson(message));
    }

    private static final class PayloadTooLargeException extends RuntimeException {
        PayloadTooLargeException(String message) {
            super(message);
        }
    }
}

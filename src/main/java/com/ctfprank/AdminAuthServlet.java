package com.ctfprank;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@WebServlet(urlPatterns = {
        "/api/admin/login",
        "/api/admin/logout",
        "/api/admin/session"
})
public class AdminAuthServlet extends HttpServlet {

    static final String SESSION_ATTR_AUTH = "ctf_friend_admin_authenticated";
    static final String SESSION_ATTR_USER = "ctf_friend_admin_username";

    private static final int MAX_LOGIN_BODY_BYTES = 4096;
    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final long LOCKOUT_WINDOW_MS = 5 * 60 * 1000L;

    private static final ConcurrentHashMap<String, FailedAttempts> FAILED_LOGINS = new ConcurrentHashMap<>();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setContentType("application/json; charset=UTF-8");
        if (!"/api/admin/session".equals(req.getServletPath())) {
            resp.setStatus(HttpServletResponse.SC_METHOD_NOT_ALLOWED);
            resp.getWriter().write(JsonUtil.errorJson("Method not allowed."));
            return;
        }

        if (!isAdminConfigured()) {
            resp.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
            resp.getWriter().write("{"
                    + "\"authenticated\":false,"
                    + "\"configured\":false,"
                    + "\"error\":" + JsonUtil.quote("Admin credentials are not configured. Set CTF_ADMIN_USER and CTF_ADMIN_PASSWORD.")
                    + "}");
            return;
        }

        String user = getAuthenticatedUser(req);
        boolean authed = user != null;
        resp.setStatus(HttpServletResponse.SC_OK);
        resp.getWriter().write("{"
                + "\"authenticated\":" + authed + ","
                + "\"configured\":true,"
                + "\"username\":" + JsonUtil.quote(authed ? user : null)
                + "}");
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setContentType("application/json; charset=UTF-8");
        String path = req.getServletPath();

        if ("/api/admin/logout".equals(path)) {
            HttpSession session = req.getSession(false);
            if (session != null) {
                session.invalidate();
            }
            resp.setStatus(HttpServletResponse.SC_OK);
            resp.getWriter().write("{\"authenticated\":false,\"message\":\"Signed out.\"}");
            return;
        }

        if (!"/api/admin/login".equals(path)) {
            resp.setStatus(HttpServletResponse.SC_METHOD_NOT_ALLOWED);
            resp.getWriter().write(JsonUtil.errorJson("Method not allowed."));
            return;
        }

        if (!isAdminConfigured()) {
            resp.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
            resp.getWriter().write(JsonUtil.errorJson(
                    "Admin credentials are not configured on the server. Set CTF_ADMIN_USER and CTF_ADMIN_PASSWORD."));
            return;
        }

        String clientKey = req.getRemoteAddr() == null ? "unknown" : req.getRemoteAddr();
        if (isRateLimited(clientKey)) {
            resp.setStatus(429);
            resp.getWriter().write(JsonUtil.errorJson(
                    "Too many failed login attempts. Please wait a few minutes and try again."));
            return;
        }

        String body = readLimitedBody(req);
        if (body == null) {
            resp.setStatus(HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE);
            resp.getWriter().write(JsonUtil.errorJson("Login payload too large."));
            return;
        }

        Map<String, Object> payload;
        try {
            payload = JsonUtil.parseObject(body);
        } catch (IllegalArgumentException e) {
            resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            resp.getWriter().write(JsonUtil.errorJson("Invalid JSON login payload."));
            return;
        }

        String username = payload.get("username") instanceof String s ? s.trim() : "";
        String password = payload.get("password") instanceof String s ? s : "";

        if (!verifyCredentials(username, password)) {
            recordFailure(clientKey);
            resp.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            resp.getWriter().write(JsonUtil.errorJson("Invalid username or password."));
            return;
        }

        FAILED_LOGINS.remove(clientKey);

        HttpSession session = req.getSession(true);
        req.changeSessionId();
        session.setAttribute(SESSION_ATTR_AUTH, Boolean.TRUE);
        session.setAttribute(SESSION_ATTR_USER, username);

        resp.setStatus(HttpServletResponse.SC_OK);
        resp.getWriter().write("{"
                + "\"authenticated\":true,"
                + "\"username\":" + JsonUtil.quote(username)
                + "}");
    }

    public static boolean isAdminConfigured() {
        String user = Database.readSetting("CTF_ADMIN_USER");
        String pass = Database.readSetting("CTF_ADMIN_PASSWORD");
        return user != null && pass != null;
    }

    public static String getAuthenticatedUser(HttpServletRequest req) {
        if (!isAdminConfigured()) {
            return null;
        }

        HttpSession session = req.getSession(false);
        if (session != null && Boolean.TRUE.equals(session.getAttribute(SESSION_ATTR_AUTH))) {
            Object u = session.getAttribute(SESSION_ATTR_USER);
            if (u instanceof String name && !name.isEmpty()) {
                return name;
            }
        }

        String authHeader = req.getHeader("Authorization");
        if (authHeader != null && authHeader.regionMatches(true, 0, "Basic ", 0, 6)) {
            String base64 = authHeader.substring(6).trim();
            try {
                byte[] decoded = Base64.getDecoder().decode(base64);
                String pair = new String(decoded, StandardCharsets.UTF_8);
                int colon = pair.indexOf(':');
                if (colon > 0) {
                    String user = pair.substring(0, colon);
                    String pass = pair.substring(colon + 1);
                    if (verifyCredentials(user, pass)) {
                        return user;
                    }
                }
            } catch (IllegalArgumentException ignored) {
                return null;
            }
        }

        return null;
    }

    private static boolean verifyCredentials(String suppliedUser, String suppliedPass) {
        String expectedUser = Database.readSetting("CTF_ADMIN_USER");
        String expectedPass = Database.readSetting("CTF_ADMIN_PASSWORD");
        if (expectedUser == null || expectedPass == null) {
            return false;
        }
        boolean userMatch = constantTimeEquals(expectedUser, suppliedUser == null ? "" : suppliedUser);
        boolean passMatch = constantTimeEquals(expectedPass, suppliedPass == null ? "" : suppliedPass);
        return userMatch & passMatch;
    }

    private static boolean constantTimeEquals(String a, String b) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hashA = md.digest(a.getBytes(StandardCharsets.UTF_8));
            md.reset();
            byte[] hashB = md.digest(b.getBytes(StandardCharsets.UTF_8));
            return MessageDigest.isEqual(hashA, hashB);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm unavailable.", e);
        }
    }

    private static boolean isRateLimited(String key) {
        FailedAttempts fa = FAILED_LOGINS.get(key);
        if (fa == null) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (now - fa.windowStart > LOCKOUT_WINDOW_MS) {
            FAILED_LOGINS.remove(key);
            return false;
        }
        return fa.count >= MAX_FAILED_ATTEMPTS;
    }

    private static void recordFailure(String key) {
        long now = System.currentTimeMillis();
        FAILED_LOGINS.compute(key, (k, existing) -> {
            if (existing == null || now - existing.windowStart > LOCKOUT_WINDOW_MS) {
                return new FailedAttempts(1, now);
            }
            return new FailedAttempts(existing.count + 1, existing.windowStart);
        });
    }

    private static String readLimitedBody(HttpServletRequest req) throws IOException {
        if (req.getContentLength() > MAX_LOGIN_BODY_BYTES) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        char[] buf = new char[512];
        int total = 0;
        try (BufferedReader reader = req.getReader()) {
            int read;
            while ((read = reader.read(buf)) != -1) {
                total += read;
                if (total > MAX_LOGIN_BODY_BYTES) {
                    return null;
                }
                sb.append(buf, 0, read);
            }
        }
        return sb.toString();
    }

    private record FailedAttempts(int count, long windowStart) {
    }
}

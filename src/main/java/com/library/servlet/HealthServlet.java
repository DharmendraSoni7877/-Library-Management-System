package com.library.servlet;

import com.library.config.DBConfig;
import com.library.util.JsonUtil;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Health check endpoint verifying MySQL JDBC connectivity.
 */
@WebServlet("/api/health")
public class HealthServlet extends BaseApiServlet {

    private static final long serialVersionUID = 1L;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Map<String, Object> payload = new LinkedHashMap<>();
        try (Connection conn = DBConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT DATABASE() AS db_name, VERSION() AS mysql_version");
             ResultSet rs = ps.executeQuery()) {
            payload.put("status", "UP");
            if (rs.next()) {
                payload.put("database", rs.getString("db_name"));
                payload.put("mysqlVersion", rs.getString("mysql_version"));
            }
            payload.put("finePerDay", DBConfig.getFinePerDay());
            payload.put("defaultLoanDays", DBConfig.getDefaultLoanDays());
            JsonUtil.sendJson(resp, HttpServletResponse.SC_OK, payload);
        } catch (Exception ex) {
            payload.put("status", "DOWN");
            payload.put("error", ex.getMessage());
            JsonUtil.sendJson(resp, HttpServletResponse.SC_SERVICE_UNAVAILABLE, payload);
        }
    }
}

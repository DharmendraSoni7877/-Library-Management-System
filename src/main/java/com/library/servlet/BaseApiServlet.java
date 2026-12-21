package com.library.servlet;

import com.library.util.JsonUtil;
import com.library.util.ValidationException;
import com.library.util.ValidationUtil;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.sql.SQLException;

/**
 * Shared base servlet providing uniform exception-to-JSON error mapping and path parsing.
 */
public abstract class BaseApiServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    @FunctionalInterface
    protected interface ApiAction {
        void execute() throws Exception;
    }

    protected void executeApi(HttpServletResponse resp, ApiAction action) throws IOException {
        try {
            action.execute();
        } catch (ValidationException ex) {
            JsonUtil.sendError(resp, ex.getStatusCode(), ex.getMessage());
        } catch (SQLException ex) {
            getServletContext().log("Database error in " + getClass().getSimpleName(), ex);
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Database error: " + ex.getMessage());
        } catch (Exception ex) {
            getServletContext().log("Unexpected error in " + getClass().getSimpleName(), ex);
            JsonUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Server error: " + ex.getMessage());
        }
    }

    /**
     * Parses /{id} from pathInfo; returns null when pathInfo is absent or "/".
     */
    protected Integer extractPathId(HttpServletRequest req) {
        String pathInfo = req.getPathInfo();
        if (pathInfo == null || pathInfo.isBlank() || "/".equals(pathInfo)) {
            return null;
        }
        String segment = pathInfo.startsWith("/") ? pathInfo.substring(1) : pathInfo;
        if (segment.endsWith("/")) {
            segment = segment.substring(0, segment.length() - 1);
        }
        if (segment.contains("/")) {
            throw new ValidationException(404, "Endpoint not found.");
        }
        return ValidationUtil.parsePositiveInt(segment, "ID");
    }
}

package com.library.servlet;

import com.library.dao.DashboardDAO;
import com.library.util.JsonUtil;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;

/**
 * Serves aggregated dashboard metrics and recent circulation activity.
 */
@WebServlet("/api/dashboard")
public class DashboardServlet extends BaseApiServlet {

    private static final long serialVersionUID = 1L;
    private final transient DashboardDAO dashboardDAO = new DashboardDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        executeApi(resp, () -> JsonUtil.sendJson(resp, HttpServletResponse.SC_OK, dashboardDAO.getSummary()));
    }
}

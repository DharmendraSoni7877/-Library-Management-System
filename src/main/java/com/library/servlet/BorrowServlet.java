package com.library.servlet;

import com.library.config.DBConfig;
import com.library.dao.BorrowDAO;
import com.library.model.BorrowRecord;
import com.library.util.JsonUtil;
import com.library.util.ValidationException;
import com.library.util.ValidationUtil;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.Map;

/**
 * Jakarta Servlet managing book issue and return circulation workflows.
 */
@WebServlet("/api/borrows/*")
public class BorrowServlet extends BaseApiServlet {

    private static final long serialVersionUID = 1L;
    private final transient BorrowDAO borrowDAO = new BorrowDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        executeApi(resp, () -> {
            String search = req.getParameter("search");
            String status = req.getParameter("status");
            int page = ValidationUtil.parseIntOrDefault(req.getParameter("page"), 1, 1, 10000);
            int pageSize = ValidationUtil.parseIntOrDefault(req.getParameter("pageSize"), 10, 1, 100);
            Map<String, Object> result = borrowDAO.listRecords(search, status, page, pageSize);
            JsonUtil.sendJson(resp, HttpServletResponse.SC_OK, result);
        });
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        executeApi(resp, () -> {
            String pathInfo = req.getPathInfo();
            if (pathInfo != null && !pathInfo.isBlank() && !"/".equals(pathInfo) && !"/issue".equals(pathInfo)) {
                throw new ValidationException(404, "Endpoint not found.");
            }
            Map<String, Object> body = JsonUtil.readJsonObject(req);
            Integer bookId = JsonUtil.getInteger(body, "bookId");
            Integer memberId = JsonUtil.getInteger(body, "memberId");
            if (bookId == null || bookId <= 0) {
                throw new ValidationException("Please select a valid book.");
            }
            if (memberId == null || memberId <= 0) {
                throw new ValidationException("Please select a valid member.");
            }

            Integer loanDays = JsonUtil.getInteger(body, "loanDays");
            int days = loanDays == null
                    ? DBConfig.getDefaultLoanDays()
                    : ValidationUtil.requireIntRange(loanDays, "Loan duration (days)", 1, 90);
            String notes = ValidationUtil.optionalTrimmed(JsonUtil.getString(body, "notes"), 255);

            BorrowRecord created = borrowDAO.issueBook(bookId, memberId, days, notes);
            JsonUtil.sendJson(resp, HttpServletResponse.SC_CREATED, created.toMap());
        });
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        executeApi(resp, () -> {
            String pathInfo = req.getPathInfo();
            if (pathInfo == null || !pathInfo.endsWith("/return")) {
                throw new ValidationException(404, "Use PUT /api/borrows/{id}/return to return a book.");
            }
            String trimmed = pathInfo.substring(1, pathInfo.length() - "/return".length());
            int recordId = ValidationUtil.parsePositiveInt(trimmed, "Borrow record ID");

            BorrowRecord returned = borrowDAO.returnBook(recordId);
            JsonUtil.sendJson(resp, HttpServletResponse.SC_OK, returned.toMap());
        });
    }
}

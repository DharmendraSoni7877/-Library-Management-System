package com.library.dao;

import com.library.config.DBConfig;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Aggregated dashboard metrics DAO for books, members, and circulation health.
 */
public class DashboardDAO {

    public Map<String, Object> getSummary() throws SQLException {
        String bookStatsSql = "SELECT COUNT(*) AS total_titles, "
                + "COALESCE(SUM(total_copies), 0) AS total_copies, "
                + "COALESCE(SUM(available_copies), 0) AS available_copies "
                + "FROM books";

        String memberStatsSql = "SELECT COUNT(*) AS total_members, "
                + "COALESCE(SUM(CASE WHEN status = 'Active' THEN 1 ELSE 0 END), 0) AS active_members "
                + "FROM members";

        String borrowStatsSql = "SELECT "
                + "COALESCE(SUM(CASE WHEN status = 'Issued' THEN 1 ELSE 0 END), 0) AS active_loans, "
                + "COALESCE(SUM(CASE WHEN status = 'Issued' AND due_date < CURDATE() THEN 1 ELSE 0 END), 0) AS overdue_loans, "
                + "COALESCE(SUM(fine_amount), 0.00) AS total_fines_collected "
                + "FROM borrow_records";

        String categorySql = "SELECT category, COUNT(*) AS title_count, COALESCE(SUM(total_copies), 0) AS copy_count "
                + "FROM books GROUP BY category ORDER BY copy_count DESC, category ASC LIMIT 8";

        String recentLoansSql = "SELECT br.record_id, b.title AS book_title, m.full_name AS member_name, "
                + "m.membership_code, br.issue_date, br.due_date, br.return_date, br.status, "
                + "CASE WHEN br.status = 'Issued' THEN GREATEST(DATEDIFF(CURDATE(), br.due_date), 0) ELSE 0 END AS overdue_days "
                + "FROM borrow_records br "
                + "JOIN books b ON b.book_id = br.book_id "
                + "JOIN members m ON m.member_id = br.member_id "
                + "ORDER BY br.record_id DESC LIMIT 6";

        try (Connection conn = DBConfig.getConnection()) {
            Map<String, Object> summary = new LinkedHashMap<>();

            try (PreparedStatement ps = conn.prepareStatement(bookStatsSql);
                 ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    summary.put("totalTitles", rs.getLong("total_titles"));
                    summary.put("totalCopies", rs.getLong("total_copies"));
                    summary.put("availableCopies", rs.getLong("available_copies"));
                }
            }

            try (PreparedStatement ps = conn.prepareStatement(memberStatsSql);
                 ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    summary.put("totalMembers", rs.getLong("total_members"));
                    summary.put("activeMembers", rs.getLong("active_members"));
                }
            }

            try (PreparedStatement ps = conn.prepareStatement(borrowStatsSql);
                 ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    summary.put("activeLoans", rs.getLong("active_loans"));
                    summary.put("overdueLoans", rs.getLong("overdue_loans"));
                    summary.put("totalFinesCollected", rs.getBigDecimal("total_fines_collected"));
                }
            }

            List<Map<String, Object>> categories = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(categorySql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> c = new LinkedHashMap<>();
                    c.put("category", rs.getString("category"));
                    c.put("titleCount", rs.getLong("title_count"));
                    c.put("copyCount", rs.getLong("copy_count"));
                    categories.add(c);
                }
            }
            summary.put("categoryBreakdown", categories);

            List<Map<String, Object>> recent = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(recentLoansSql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("recordId", rs.getInt("record_id"));
                    row.put("bookTitle", rs.getString("book_title"));
                    row.put("memberName", rs.getString("member_name"));
                    row.put("membershipCode", rs.getString("membership_code"));
                    row.put("issueDate", rs.getString("issue_date"));
                    row.put("dueDate", rs.getString("due_date"));
                    row.put("returnDate", rs.getString("return_date"));
                    row.put("status", rs.getString("status"));
                    row.put("overdueDays", rs.getLong("overdue_days"));
                    recent.add(row);
                }
            }
            summary.put("recentActivity", recent);

            return summary;
        }
    }
}

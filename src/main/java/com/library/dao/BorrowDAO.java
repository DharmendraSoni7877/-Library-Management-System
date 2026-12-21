package com.library.dao;

import com.library.config.DBConfig;
import com.library.model.BorrowRecord;
import com.library.util.ValidationException;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Transactional JDBC DAO for issuing and returning books with row-level locking
 * to prevent concurrent overselling of book copies or member loan limits.
 */
public class BorrowDAO {

    public Map<String, Object> listRecords(
            String search,
            String statusFilter,
            int page,
            int pageSize) throws SQLException {

        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> params = new ArrayList<>();

        if (search != null && !search.isBlank()) {
            String like = "%" + search.trim() + "%";
            where.append(" AND (b.title LIKE ? OR b.isbn LIKE ? OR m.full_name LIKE ? OR m.membership_code LIKE ?) ");
            for (int i = 0; i < 4; i++) {
                params.add(like);
            }
        }

        if ("Issued".equalsIgnoreCase(statusFilter)) {
            where.append(" AND br.status = 'Issued' ");
        } else if ("Overdue".equalsIgnoreCase(statusFilter)) {
            where.append(" AND br.status = 'Issued' AND br.due_date < CURDATE() ");
        } else if ("Returned".equalsIgnoreCase(statusFilter)) {
            where.append(" AND br.status = 'Returned' ");
        }

        String countSql = "SELECT COUNT(*) FROM borrow_records br "
                + "JOIN books b ON b.book_id = br.book_id "
                + "JOIN members m ON m.member_id = br.member_id " + where;

        String dataSql = "SELECT br.record_id, br.book_id, b.isbn AS book_isbn, b.title AS book_title, "
                + "br.member_id, m.membership_code, m.full_name AS member_name, "
                + "br.issue_date, br.due_date, br.return_date, br.status, br.fine_amount, br.notes, "
                + "CASE WHEN br.status = 'Issued' THEN GREATEST(DATEDIFF(CURDATE(), br.due_date), 0) "
                + "ELSE GREATEST(DATEDIFF(br.return_date, br.due_date), 0) END AS overdue_days "
                + "FROM borrow_records br "
                + "JOIN books b ON b.book_id = br.book_id "
                + "JOIN members m ON m.member_id = br.member_id "
                + where
                + " ORDER BY CASE WHEN br.status = 'Issued' THEN 0 ELSE 1 END ASC, br.due_date ASC, br.record_id DESC "
                + " LIMIT ? OFFSET ?";

        try (Connection conn = DBConfig.getConnection()) {
            long total;
            try (PreparedStatement countStmt = conn.prepareStatement(countSql)) {
                int idx = 1;
                for (Object p : params) {
                    countStmt.setObject(idx++, p);
                }
                try (ResultSet rs = countStmt.executeQuery()) {
                    total = rs.next() ? rs.getLong(1) : 0L;
                }
            }

            List<Map<String, Object>> items = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(dataSql)) {
                int idx = 1;
                for (Object p : params) {
                    ps.setObject(idx++, p);
                }
                ps.setInt(idx++, pageSize);
                ps.setInt(idx, (page - 1) * pageSize);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        items.add(mapRow(rs).toMap());
                    }
                }
            }

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("items", items);
            result.put("total", total);
            result.put("page", page);
            result.put("pageSize", pageSize);
            result.put("totalPages", Math.max(1, (int) Math.ceil((double) total / pageSize)));
            result.put("finePerDay", DBConfig.getFinePerDay());
            result.put("defaultLoanDays", DBConfig.getDefaultLoanDays());
            return result;
        }
    }

    public BorrowRecord issueBook(int bookId, int memberId, int loanDays, String notes) throws SQLException {
        String lockBookSql = "SELECT title, available_copies FROM books WHERE book_id = ? FOR UPDATE";
        String lockMemberSql = "SELECT full_name, status, max_books FROM members WHERE member_id = ? FOR UPDATE";
        String activeCountSql = "SELECT COUNT(*) FROM borrow_records WHERE member_id = ? AND status = 'Issued'";
        String insertSql = "INSERT INTO borrow_records (book_id, member_id, issue_date, due_date, status, fine_amount, notes) "
                + "VALUES (?, ?, ?, ?, 'Issued', 0.00, ?)";
        String decBookSql = "UPDATE books SET available_copies = available_copies - 1 WHERE book_id = ?";

        try (Connection conn = DBConfig.getConnection()) {
            conn.setAutoCommit(false);
            try {
                String bookTitle;
                int available;
                try (PreparedStatement ps = conn.prepareStatement(lockBookSql)) {
                    ps.setInt(1, bookId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            throw new ValidationException(404, "Selected book was not found.");
                        }
                        bookTitle = rs.getString("title");
                        available = rs.getInt("available_copies");
                    }
                }
                if (available <= 0) {
                    throw new ValidationException(409, "No copies of '" + bookTitle + "' are currently available.");
                }

                String memberName;
                String memberStatus;
                int maxBooks;
                try (PreparedStatement ps = conn.prepareStatement(lockMemberSql)) {
                    ps.setInt(1, memberId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            throw new ValidationException(404, "Selected member was not found.");
                        }
                        memberName = rs.getString("full_name");
                        memberStatus = rs.getString("status");
                        maxBooks = rs.getInt("max_books");
                    }
                }
                if (!"Active".equalsIgnoreCase(memberStatus)) {
                    throw new ValidationException(409,
                            "Member '" + memberName + "' is currently " + memberStatus + " and cannot borrow books.");
                }

                int currentLoans;
                try (PreparedStatement ps = conn.prepareStatement(activeCountSql)) {
                    ps.setInt(1, memberId);
                    try (ResultSet rs = ps.executeQuery()) {
                        currentLoans = rs.next() ? rs.getInt(1) : 0;
                    }
                }
                if (currentLoans >= maxBooks) {
                    throw new ValidationException(409,
                            memberName + " has reached their borrowing limit (" + currentLoans + "/" + maxBooks + ").");
                }

                LocalDate issueDate = LocalDate.now();
                LocalDate dueDate = issueDate.plusDays(loanDays);
                int generatedId;
                try (PreparedStatement ps = conn.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS)) {
                    ps.setInt(1, bookId);
                    ps.setInt(2, memberId);
                    ps.setDate(3, Date.valueOf(issueDate));
                    ps.setDate(4, Date.valueOf(dueDate));
                    ps.setString(5, notes != null ? notes : "");
                    ps.executeUpdate();
                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        if (!keys.next()) {
                            throw new SQLException("Failed to retrieve borrow record ID.");
                        }
                        generatedId = keys.getInt(1);
                    }
                }

                try (PreparedStatement ps = conn.prepareStatement(decBookSql)) {
                    ps.setInt(1, bookId);
                    ps.executeUpdate();
                }

                conn.commit();
                return findById(generatedId);
            } catch (RuntimeException | SQLException ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    public BorrowRecord returnBook(int recordId) throws SQLException {
        String lockBorrowSql = "SELECT book_id, status, GREATEST(DATEDIFF(CURDATE(), due_date), 0) AS overdue_days "
                + "FROM borrow_records WHERE record_id = ? FOR UPDATE";
        String updateBorrowSql = "UPDATE borrow_records SET return_date = CURDATE(), status = 'Returned', fine_amount = ? "
                + "WHERE record_id = ?";
        String incBookSql = "UPDATE books SET available_copies = LEAST(total_copies, available_copies + 1) WHERE book_id = ?";

        try (Connection conn = DBConfig.getConnection()) {
            conn.setAutoCommit(false);
            try {
                int bookId;
                String status;
                long overdueDays;
                try (PreparedStatement ps = conn.prepareStatement(lockBorrowSql)) {
                    ps.setInt(1, recordId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            throw new ValidationException(404, "Borrow record not found.");
                        }
                        bookId = rs.getInt("book_id");
                        status = rs.getString("status");
                        overdueDays = rs.getLong("overdue_days");
                    }
                }

                if ("Returned".equalsIgnoreCase(status)) {
                    throw new ValidationException(409, "This book has already been returned.");
                }

                BigDecimal fine = DBConfig.getFinePerDay().multiply(BigDecimal.valueOf(overdueDays));

                try (PreparedStatement ps = conn.prepareStatement(updateBorrowSql)) {
                    ps.setBigDecimal(1, fine);
                    ps.setInt(2, recordId);
                    ps.executeUpdate();
                }

                try (PreparedStatement ps = conn.prepareStatement(incBookSql)) {
                    ps.setInt(1, bookId);
                    ps.executeUpdate();
                }

                conn.commit();
                return findById(recordId);
            } catch (RuntimeException | SQLException ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    public BorrowRecord findById(int recordId) throws SQLException {
        String sql = "SELECT br.record_id, br.book_id, b.isbn AS book_isbn, b.title AS book_title, "
                + "br.member_id, m.membership_code, m.full_name AS member_name, "
                + "br.issue_date, br.due_date, br.return_date, br.status, br.fine_amount, br.notes, "
                + "CASE WHEN br.status = 'Issued' THEN GREATEST(DATEDIFF(CURDATE(), br.due_date), 0) "
                + "ELSE GREATEST(DATEDIFF(br.return_date, br.due_date), 0) END AS overdue_days "
                + "FROM borrow_records br "
                + "JOIN books b ON b.book_id = br.book_id "
                + "JOIN members m ON m.member_id = br.member_id "
                + "WHERE br.record_id = ?";
        try (Connection conn = DBConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, recordId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        }
    }

    private static BorrowRecord mapRow(ResultSet rs) throws SQLException {
        BorrowRecord r = new BorrowRecord();
        r.setRecordId(rs.getInt("record_id"));
        r.setBookId(rs.getInt("book_id"));
        r.setBookIsbn(rs.getString("book_isbn"));
        r.setBookTitle(rs.getString("book_title"));
        r.setMemberId(rs.getInt("member_id"));
        r.setMembershipCode(rs.getString("membership_code"));
        r.setMemberName(rs.getString("member_name"));
        r.setIssueDate(rs.getString("issue_date"));
        r.setDueDate(rs.getString("due_date"));
        r.setReturnDate(rs.getString("return_date"));
        r.setStatus(rs.getString("status"));
        r.setFineAmount(rs.getBigDecimal("fine_amount"));
        r.setOverdueDays(rs.getLong("overdue_days"));
        r.setNotes(rs.getString("notes"));
        return r;
    }
}

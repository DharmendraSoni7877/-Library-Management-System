package com.library.dao;

import com.library.config.DBConfig;
import com.library.model.Book;
import com.library.util.ValidationException;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * JDBC Data Access Object for managing book records with indexed filtering,
 * pagination, transactional copy-count adjustments, and bulk operations.
 */
public class BookDAO {

    private static final Map<String, String> SORT_COLUMNS = Map.of(
            "bookId", "book_id",
            "title", "title",
            "author", "author",
            "category", "category",
            "publishYear", "publish_year",
            "availableCopies", "available_copies",
            "totalCopies", "total_copies"
    );

    public Map<String, Object> findAll(
            String search,
            String category,
            String availability,
            String sortBy,
            String sortDir,
            int page,
            int pageSize) throws SQLException {

        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> params = new ArrayList<>();

        if (search != null && !search.isBlank()) {
            String like = "%" + search.trim() + "%";
            where.append(" AND (title LIKE ? OR author LIKE ? OR isbn LIKE ? OR publisher LIKE ? OR shelf_location LIKE ?) ");
            for (int i = 0; i < 5; i++) {
                params.add(like);
            }
        }

        if (category != null && !category.isBlank() && !"All".equalsIgnoreCase(category.trim())) {
            where.append(" AND category = ? ");
            params.add(category.trim());
        }

        if ("available".equalsIgnoreCase(availability)) {
            where.append(" AND available_copies > 0 ");
        } else if ("out".equalsIgnoreCase(availability)) {
            where.append(" AND available_copies = 0 ");
        }

        String orderCol = SORT_COLUMNS.getOrDefault(sortBy != null ? sortBy : "", "book_id");
        String dir = "asc".equalsIgnoreCase(sortDir) ? "ASC" : "DESC";

        String countSql = "SELECT COUNT(*) FROM books " + where;
        String dataSql = "SELECT book_id, isbn, title, author, category, publisher, publish_year, "
                + "shelf_location, total_copies, available_copies, created_at, updated_at "
                + "FROM books " + where
                + " ORDER BY " + orderCol + " " + dir + ", book_id DESC LIMIT ? OFFSET ?";

        try (Connection conn = DBConfig.getConnection()) {
            long total;
            try (PreparedStatement countStmt = conn.prepareStatement(countSql)) {
                bindParams(countStmt, params);
                try (ResultSet rs = countStmt.executeQuery()) {
                    total = rs.next() ? rs.getLong(1) : 0L;
                }
            }

            List<Map<String, Object>> items = new ArrayList<>();
            try (PreparedStatement dataStmt = conn.prepareStatement(dataSql)) {
                int idx = bindParams(dataStmt, params);
                dataStmt.setInt(idx++, pageSize);
                dataStmt.setInt(idx, (page - 1) * pageSize);
                try (ResultSet rs = dataStmt.executeQuery()) {
                    while (rs.next()) {
                        items.add(mapRow(rs).toMap());
                    }
                }
            }

            List<String> categories = listCategories(conn);

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("items", items);
            result.put("total", total);
            result.put("page", page);
            result.put("pageSize", pageSize);
            result.put("totalPages", Math.max(1, (int) Math.ceil((double) total / pageSize)));
            result.put("categories", categories);
            return result;
        }
    }

    public Book findById(int bookId) throws SQLException {
        String sql = "SELECT book_id, isbn, title, author, category, publisher, publish_year, "
                + "shelf_location, total_copies, available_copies, created_at, updated_at "
                + "FROM books WHERE book_id = ?";
        try (Connection conn = DBConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, bookId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        }
    }

    public Book create(Book book) throws SQLException {
        String sql = "INSERT INTO books (isbn, title, author, category, publisher, publish_year, "
                + "shelf_location, total_copies, available_copies) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = DBConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, book.getIsbn());
            ps.setString(2, book.getTitle());
            ps.setString(3, book.getAuthor());
            ps.setString(4, book.getCategory());
            ps.setString(5, book.getPublisher());
            if (book.getPublishYear() != null) {
                ps.setInt(6, book.getPublishYear());
            } else {
                ps.setNull(6, Types.INTEGER);
            }
            ps.setString(7, book.getShelfLocation());
            ps.setInt(8, book.getTotalCopies());
            ps.setInt(9, book.getTotalCopies());

            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return findById(keys.getInt(1));
                }
            }
            throw new SQLException("Failed to retrieve generated book ID.");
        } catch (SQLIntegrityConstraintViolationException ex) {
            throw new ValidationException(409, "A book with ISBN '" + book.getIsbn() + "' already exists.");
        }
    }

    public Book update(Book book) throws SQLException {
        String lockSql = "SELECT total_copies, available_copies FROM books WHERE book_id = ? FOR UPDATE";
        String updateSql = "UPDATE books SET isbn = ?, title = ?, author = ?, category = ?, publisher = ?, "
                + "publish_year = ?, shelf_location = ?, total_copies = ?, available_copies = ? WHERE book_id = ?";

        try (Connection conn = DBConfig.getConnection()) {
            conn.setAutoCommit(false);
            try {
                int existingTotal;
                int existingAvailable;
                try (PreparedStatement lockStmt = conn.prepareStatement(lockSql)) {
                    lockStmt.setInt(1, book.getBookId());
                    try (ResultSet rs = lockStmt.executeQuery()) {
                        if (!rs.next()) {
                            conn.rollback();
                            return null;
                        }
                        existingTotal = rs.getInt("total_copies");
                        existingAvailable = rs.getInt("available_copies");
                    }
                }

                int issuedCopies = Math.max(0, existingTotal - existingAvailable);
                if (book.getTotalCopies() < issuedCopies) {
                    throw new ValidationException(409,
                            "Cannot reduce total copies to " + book.getTotalCopies()
                                    + " because " + issuedCopies + " copy/copies are currently issued.");
                }
                int newAvailable = book.getTotalCopies() - issuedCopies;

                try (PreparedStatement ps = conn.prepareStatement(updateSql)) {
                    ps.setString(1, book.getIsbn());
                    ps.setString(2, book.getTitle());
                    ps.setString(3, book.getAuthor());
                    ps.setString(4, book.getCategory());
                    ps.setString(5, book.getPublisher());
                    if (book.getPublishYear() != null) {
                        ps.setInt(6, book.getPublishYear());
                    } else {
                        ps.setNull(6, Types.INTEGER);
                    }
                    ps.setString(7, book.getShelfLocation());
                    ps.setInt(8, book.getTotalCopies());
                    ps.setInt(9, newAvailable);
                    ps.setInt(10, book.getBookId());
                    ps.executeUpdate();
                }

                conn.commit();
                return findById(book.getBookId());
            } catch (SQLIntegrityConstraintViolationException ex) {
                conn.rollback();
                throw new ValidationException(409, "Another book already uses ISBN '" + book.getIsbn() + "'.");
            } catch (RuntimeException | SQLException ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    public boolean delete(int bookId) throws SQLException {
        String checkLoansSql = "SELECT "
                + "SUM(CASE WHEN status = 'Issued' THEN 1 ELSE 0 END) AS active_count, "
                + "COUNT(*) AS total_history "
                + "FROM borrow_records WHERE book_id = ?";
        String deleteSql = "DELETE FROM books WHERE book_id = ?";

        try (Connection conn = DBConfig.getConnection()) {
            try (PreparedStatement check = conn.prepareStatement(checkLoansSql)) {
                check.setInt(1, bookId);
                try (ResultSet rs = check.executeQuery()) {
                    if (rs.next()) {
                        int active = rs.getInt("active_count");
                        int history = rs.getInt("total_history");
                        if (active > 0) {
                            throw new ValidationException(409,
                                    "Cannot delete book: " + active + " copy/copies are currently issued.");
                        }
                        if (history > 0) {
                            throw new ValidationException(409,
                                    "Cannot delete book with existing borrow history. Edit total copies to 0 to retire it.");
                        }
                    }
                }
            }

            try (PreparedStatement ps = conn.prepareStatement(deleteSql)) {
                ps.setInt(1, bookId);
                return ps.executeUpdate() > 0;
            }
        }
    }

    public int bulkDelete(List<Integer> bookIds) throws SQLException {
        if (bookIds == null || bookIds.isEmpty()) {
            throw new ValidationException("Select at least one book to delete.");
        }
        String placeholders = String.join(",", bookIds.stream().map(id -> "?").toList());
        String checkSql = "SELECT b.title, COUNT(br.record_id) AS refs "
                + "FROM books b LEFT JOIN borrow_records br ON br.book_id = b.book_id "
                + "WHERE b.book_id IN (" + placeholders + ") "
                + "GROUP BY b.book_id, b.title HAVING refs > 0 LIMIT 1";
        String deleteSql = "DELETE FROM books WHERE book_id IN (" + placeholders + ")";

        try (Connection conn = DBConfig.getConnection()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement check = conn.prepareStatement(checkSql)) {
                    for (int i = 0; i < bookIds.size(); i++) {
                        check.setInt(i + 1, bookIds.get(i));
                    }
                    try (ResultSet rs = check.executeQuery()) {
                        if (rs.next()) {
                            throw new ValidationException(409,
                                    "Cannot bulk-delete: '" + rs.getString("title") + "' has circulation history.");
                        }
                    }
                }

                int deleted;
                try (PreparedStatement del = conn.prepareStatement(deleteSql)) {
                    for (int i = 0; i < bookIds.size(); i++) {
                        del.setInt(i + 1, bookIds.get(i));
                    }
                    deleted = del.executeUpdate();
                }
                conn.commit();
                return deleted;
            } catch (RuntimeException | SQLException ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    private List<String> listCategories(Connection conn) throws SQLException {
        List<String> categories = new ArrayList<>();
        String sql = "SELECT DISTINCT category FROM books ORDER BY category ASC";
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                categories.add(rs.getString(1));
            }
        }
        return categories;
    }

    private static int bindParams(PreparedStatement ps, List<Object> params) throws SQLException {
        int idx = 1;
        for (Object p : params) {
            ps.setObject(idx++, p);
        }
        return idx;
    }

    private static Book mapRow(ResultSet rs) throws SQLException {
        Book book = new Book();
        book.setBookId(rs.getInt("book_id"));
        book.setIsbn(rs.getString("isbn"));
        book.setTitle(rs.getString("title"));
        book.setAuthor(rs.getString("author"));
        book.setCategory(rs.getString("category"));
        book.setPublisher(rs.getString("publisher"));
        int year = rs.getInt("publish_year");
        book.setPublishYear(rs.wasNull() ? null : year);
        book.setShelfLocation(rs.getString("shelf_location"));
        book.setTotalCopies(rs.getInt("total_copies"));
        book.setAvailableCopies(rs.getInt("available_copies"));
        book.setCreatedAt(rs.getString("created_at"));
        book.setUpdatedAt(rs.getString("updated_at"));
        return book;
    }
}

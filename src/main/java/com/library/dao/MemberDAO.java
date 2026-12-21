package com.library.dao;

import com.library.config.DBConfig;
import com.library.model.Member;
import com.library.util.ValidationException;
import com.library.util.ValidationUtil;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * JDBC Data Access Object for library member CRUD and active-loan tracking.
 */
public class MemberDAO {

    private static final Map<String, String> SORT_COLUMNS = Map.of(
            "memberId", "m.member_id",
            "membershipCode", "m.membership_code",
            "fullName", "m.full_name",
            "memberType", "m.member_type",
            "status", "m.status",
            "joinedDate", "m.joined_date",
            "activeLoans", "active_loans"
    );

    public Map<String, Object> findAll(
            String search,
            String memberType,
            String status,
            String sortBy,
            String sortDir,
            int page,
            int pageSize) throws SQLException {

        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> params = new ArrayList<>();

        if (search != null && !search.isBlank()) {
            String like = "%" + search.trim() + "%";
            where.append(" AND (m.full_name LIKE ? OR m.membership_code LIKE ? OR m.email LIKE ? OR m.phone LIKE ?) ");
            for (int i = 0; i < 4; i++) {
                params.add(like);
            }
        }

        if (memberType != null && !memberType.isBlank() && !"All".equalsIgnoreCase(memberType.trim())) {
            where.append(" AND m.member_type = ? ");
            params.add(memberType.trim());
        }

        if (status != null && !status.isBlank() && !"All".equalsIgnoreCase(status.trim())) {
            where.append(" AND m.status = ? ");
            params.add(status.trim());
        }

        String orderCol = SORT_COLUMNS.getOrDefault(sortBy != null ? sortBy : "", "m.member_id");
        String dir = "asc".equalsIgnoreCase(sortDir) ? "ASC" : "DESC";

        String countSql = "SELECT COUNT(*) FROM members m " + where;
        String dataSql = "SELECT m.member_id, m.membership_code, m.full_name, m.email, m.phone, "
                + "m.member_type, m.status, m.max_books, m.joined_date, m.created_at, m.updated_at, "
                + "COALESCE(l.active_loans, 0) AS active_loans "
                + "FROM members m "
                + "LEFT JOIN (SELECT member_id, COUNT(*) AS active_loans FROM borrow_records "
                + "WHERE status = 'Issued' GROUP BY member_id) l ON l.member_id = m.member_id "
                + where
                + " ORDER BY " + orderCol + " " + dir + ", m.member_id DESC LIMIT ? OFFSET ?";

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

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("items", items);
            result.put("total", total);
            result.put("page", page);
            result.put("pageSize", pageSize);
            result.put("totalPages", Math.max(1, (int) Math.ceil((double) total / pageSize)));
            return result;
        }
    }

    public Member findById(int memberId) throws SQLException {
        String sql = "SELECT m.member_id, m.membership_code, m.full_name, m.email, m.phone, "
                + "m.member_type, m.status, m.max_books, m.joined_date, m.created_at, m.updated_at, "
                + "(SELECT COUNT(*) FROM borrow_records br WHERE br.member_id = m.member_id AND br.status = 'Issued') AS active_loans "
                + "FROM members m WHERE m.member_id = ?";
        try (Connection conn = DBConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, memberId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        }
    }

    public Member create(Member member) throws SQLException {
        String code = member.getMembershipCode();
        if (code == null || code.isBlank()) {
            code = generateNextCode();
        }
        LocalDate joined = ValidationUtil.parseDateOrToday(member.getJoinedDate(), "Joined date");

        String sql = "INSERT INTO members (membership_code, full_name, email, phone, member_type, status, max_books, joined_date) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = DBConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, code);
            ps.setString(2, member.getFullName());
            ps.setString(3, member.getEmail());
            ps.setString(4, member.getPhone());
            ps.setString(5, member.getMemberType());
            ps.setString(6, member.getStatus());
            ps.setInt(7, member.getMaxBooks());
            ps.setDate(8, Date.valueOf(joined));

            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return findById(keys.getInt(1));
                }
            }
            throw new SQLException("Failed to retrieve generated member ID.");
        } catch (SQLIntegrityConstraintViolationException ex) {
            throw new ValidationException(409, "A member with that email or membership code already exists.");
        }
    }

    public Member update(Member member) throws SQLException {
        String sql = "UPDATE members SET membership_code = ?, full_name = ?, email = ?, phone = ?, "
                + "member_type = ?, status = ?, max_books = ?, joined_date = ? WHERE member_id = ?";
        try (Connection conn = DBConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, member.getMembershipCode());
            ps.setString(2, member.getFullName());
            ps.setString(3, member.getEmail());
            ps.setString(4, member.getPhone());
            ps.setString(5, member.getMemberType());
            ps.setString(6, member.getStatus());
            ps.setInt(7, member.getMaxBooks());
            LocalDate joined = ValidationUtil.parseDateOrToday(member.getJoinedDate(), "Joined date");
            ps.setDate(8, Date.valueOf(joined));
            ps.setInt(9, member.getMemberId());

            int updated = ps.executeUpdate();
            if (updated == 0) {
                return null;
            }
            return findById(member.getMemberId());
        } catch (SQLIntegrityConstraintViolationException ex) {
            throw new ValidationException(409, "Email or membership code already belongs to another member.");
        }
    }

    public boolean delete(int memberId) throws SQLException {
        String checkSql = "SELECT "
                + "SUM(CASE WHEN status = 'Issued' THEN 1 ELSE 0 END) AS active_count, "
                + "COUNT(*) AS total_history "
                + "FROM borrow_records WHERE member_id = ?";
        String deleteSql = "DELETE FROM members WHERE member_id = ?";

        try (Connection conn = DBConfig.getConnection()) {
            try (PreparedStatement check = conn.prepareStatement(checkSql)) {
                check.setInt(1, memberId);
                try (ResultSet rs = check.executeQuery()) {
                    if (rs.next()) {
                        int active = rs.getInt("active_count");
                        int history = rs.getInt("total_history");
                        if (active > 0) {
                            throw new ValidationException(409,
                                    "Cannot delete member: they currently have " + active + " unreturned book(s).");
                        }
                        if (history > 0) {
                            throw new ValidationException(409,
                                    "Cannot delete member with circulation history. Change status to Suspended or Expired instead.");
                        }
                    }
                }
            }

            try (PreparedStatement ps = conn.prepareStatement(deleteSql)) {
                ps.setInt(1, memberId);
                return ps.executeUpdate() > 0;
            }
        }
    }

    private String generateNextCode() throws SQLException {
        String sql = "SELECT COALESCE(MAX(member_id), 0) + 1001 AS next_num FROM members";
        try (Connection conn = DBConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            int nextNum = rs.next() ? rs.getInt("next_num") : 1001;
            return "LIB-" + nextNum;
        }
    }

    private static int bindParams(PreparedStatement ps, List<Object> params) throws SQLException {
        int idx = 1;
        for (Object p : params) {
            ps.setObject(idx++, p);
        }
        return idx;
    }

    private static Member mapRow(ResultSet rs) throws SQLException {
        Member m = new Member();
        m.setMemberId(rs.getInt("member_id"));
        m.setMembershipCode(rs.getString("membership_code"));
        m.setFullName(rs.getString("full_name"));
        m.setEmail(rs.getString("email"));
        m.setPhone(rs.getString("phone"));
        m.setMemberType(rs.getString("member_type"));
        m.setStatus(rs.getString("status"));
        m.setMaxBooks(rs.getInt("max_books"));
        m.setJoinedDate(rs.getString("joined_date"));
        m.setActiveLoans(rs.getInt("active_loans"));
        m.setCreatedAt(rs.getString("created_at"));
        m.setUpdatedAt(rs.getString("updated_at"));
        return m;
    }
}

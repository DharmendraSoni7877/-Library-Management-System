package com.library.servlet;

import com.library.dao.MemberDAO;
import com.library.model.Member;
import com.library.util.JsonUtil;
import com.library.util.ValidationException;
import com.library.util.ValidationUtil;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.Map;

/**
 * REST-style Jakarta Servlet providing full CRUD operations for library members.
 */
@WebServlet("/api/members/*")
public class MembersServlet extends BaseApiServlet {

    private static final long serialVersionUID = 1L;
    private final transient MemberDAO memberDAO = new MemberDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        executeApi(resp, () -> {
            Integer id = extractPathId(req);
            if (id != null) {
                Member member = memberDAO.findById(id);
                if (member == null) {
                    JsonUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Member not found.");
                    return;
                }
                JsonUtil.sendJson(resp, HttpServletResponse.SC_OK, member.toMap());
                return;
            }

            String search = req.getParameter("search");
            String memberType = req.getParameter("memberType");
            String status = req.getParameter("status");
            String sortBy = req.getParameter("sortBy");
            String sortDir = req.getParameter("sortDir");
            int page = ValidationUtil.parseIntOrDefault(req.getParameter("page"), 1, 1, 10000);
            int pageSize = ValidationUtil.parseIntOrDefault(req.getParameter("pageSize"), 8, 1, 100);

            Map<String, Object> result = memberDAO.findAll(search, memberType, status, sortBy, sortDir, page, pageSize);
            JsonUtil.sendJson(resp, HttpServletResponse.SC_OK, result);
        });
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        executeApi(resp, () -> {
            if (extractPathId(req) != null) {
                throw new ValidationException(404, "Endpoint not found.");
            }
            Map<String, Object> body = JsonUtil.readJsonObject(req);
            Member member = parseAndValidateMember(body, false);
            Member created = memberDAO.create(member);
            JsonUtil.sendJson(resp, HttpServletResponse.SC_CREATED, created.toMap());
        });
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        executeApi(resp, () -> {
            Integer id = extractPathId(req);
            if (id == null) {
                throw new ValidationException("Member ID is required in the URL path.");
            }
            Member existing = memberDAO.findById(id);
            if (existing == null) {
                JsonUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Member not found.");
                return;
            }

            Map<String, Object> body = JsonUtil.readJsonObject(req);
            Member member = parseAndValidateMember(body, true);
            member.setMemberId(id);
            if (member.getMembershipCode().isBlank()) {
                member.setMembershipCode(existing.getMembershipCode());
            }

            Member updated = memberDAO.update(member);
            JsonUtil.sendJson(resp, HttpServletResponse.SC_OK, updated.toMap());
        });
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        executeApi(resp, () -> {
            Integer id = extractPathId(req);
            if (id == null) {
                throw new ValidationException("Member ID is required in the URL path.");
            }
            boolean deleted = memberDAO.delete(id);
            if (!deleted) {
                JsonUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Member not found.");
                return;
            }
            JsonUtil.sendJson(resp, HttpServletResponse.SC_OK, Map.of("deleted", true, "memberId", id));
        });
    }

    private Member parseAndValidateMember(Map<String, Object> body, boolean isUpdate) {
        Member m = new Member();
        m.setMembershipCode(ValidationUtil.optionalTrimmed(JsonUtil.getString(body, "membershipCode"), 20));
        m.setFullName(ValidationUtil.requireNonBlank(JsonUtil.getString(body, "fullName"), "Full name", 150));
        m.setEmail(ValidationUtil.requireEmail(JsonUtil.getString(body, "email")));
        m.setPhone(ValidationUtil.requirePhone(JsonUtil.getString(body, "phone")));
        m.setMemberType(ValidationUtil.requireMemberType(JsonUtil.getString(body, "memberType")));

        String rawStatus = JsonUtil.getString(body, "status");
        if (!isUpdate && (rawStatus == null || rawStatus.isBlank())) {
            rawStatus = "Active";
        }
        m.setStatus(ValidationUtil.requireMemberStatus(rawStatus));

        Integer maxBooks = JsonUtil.getInteger(body, "maxBooks");
        if (maxBooks == null) {
            maxBooks = switch (m.getMemberType()) {
                case "Faculty" -> 8;
                case "Student" -> 4;
                default -> 3;
            };
        } else {
            ValidationUtil.requireIntRange(maxBooks, "Max books", 1, 25);
        }
        m.setMaxBooks(maxBooks);

        String joinedDate = ValidationUtil.optionalTrimmed(JsonUtil.getString(body, "joinedDate"), 15);
        if (!joinedDate.isBlank()) {
            ValidationUtil.parseDateOrToday(joinedDate, "Joined date");
        }
        m.setJoinedDate(joinedDate);
        return m;
    }
}

package com.library.servlet;

import com.library.dao.BookDAO;
import com.library.model.Book;
import com.library.util.JsonUtil;
import com.library.util.ValidationException;
import com.library.util.ValidationUtil;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * REST-style Jakarta Servlet providing full CRUD and bulk deletion for books.
 */
@WebServlet("/api/books/*")
public class BooksServlet extends BaseApiServlet {

    private static final long serialVersionUID = 1L;
    private final transient BookDAO bookDAO = new BookDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        executeApi(resp, () -> {
            Integer id = extractPathId(req);
            if (id != null) {
                Book book = bookDAO.findById(id);
                if (book == null) {
                    JsonUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Book not found.");
                    return;
                }
                JsonUtil.sendJson(resp, HttpServletResponse.SC_OK, book.toMap());
                return;
            }

            String search = req.getParameter("search");
            String category = req.getParameter("category");
            String availability = req.getParameter("availability");
            String sortBy = req.getParameter("sortBy");
            String sortDir = req.getParameter("sortDir");
            int page = ValidationUtil.parseIntOrDefault(req.getParameter("page"), 1, 1, 10000);
            int pageSize = ValidationUtil.parseIntOrDefault(req.getParameter("pageSize"), 8, 1, 100);

            Map<String, Object> result = bookDAO.findAll(search, category, availability, sortBy, sortDir, page, pageSize);
            JsonUtil.sendJson(resp, HttpServletResponse.SC_OK, result);
        });
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        executeApi(resp, () -> {
            String pathInfo = req.getPathInfo();
            if ("/bulk-delete".equals(pathInfo)) {
                Map<String, Object> body = JsonUtil.readJsonObject(req);
                List<Integer> ids = JsonUtil.getIntList(body, "ids");
                int deleted = bookDAO.bulkDelete(ids);
                JsonUtil.sendJson(resp, HttpServletResponse.SC_OK, Map.of("deleted", deleted));
                return;
            }

            if (pathInfo != null && !pathInfo.isBlank() && !"/".equals(pathInfo)) {
                throw new ValidationException(404, "Endpoint not found.");
            }

            Map<String, Object> body = JsonUtil.readJsonObject(req);
            Book book = parseAndValidateBook(body);
            Book created = bookDAO.create(book);
            JsonUtil.sendJson(resp, HttpServletResponse.SC_CREATED, created.toMap());
        });
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        executeApi(resp, () -> {
            Integer id = extractPathId(req);
            if (id == null) {
                throw new ValidationException("Book ID is required in the URL path.");
            }
            Map<String, Object> body = JsonUtil.readJsonObject(req);
            Book book = parseAndValidateBook(body);
            book.setBookId(id);

            Book updated = bookDAO.update(book);
            if (updated == null) {
                JsonUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Book not found.");
                return;
            }
            JsonUtil.sendJson(resp, HttpServletResponse.SC_OK, updated.toMap());
        });
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        executeApi(resp, () -> {
            Integer id = extractPathId(req);
            if (id == null) {
                throw new ValidationException("Book ID is required in the URL path.");
            }
            boolean deleted = bookDAO.delete(id);
            if (!deleted) {
                JsonUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Book not found.");
                return;
            }
            JsonUtil.sendJson(resp, HttpServletResponse.SC_OK, Map.of("deleted", true, "bookId", id));
        });
    }

    private Book parseAndValidateBook(Map<String, Object> body) {
        Book book = new Book();
        book.setIsbn(ValidationUtil.requireIsbn(JsonUtil.getString(body, "isbn")));
        book.setTitle(ValidationUtil.requireNonBlank(JsonUtil.getString(body, "title"), "Title", 200));
        book.setAuthor(ValidationUtil.requireNonBlank(JsonUtil.getString(body, "author"), "Author", 150));
        book.setCategory(ValidationUtil.requireNonBlank(JsonUtil.getString(body, "category"), "Category", 80));
        book.setPublisher(ValidationUtil.optionalTrimmed(JsonUtil.getString(body, "publisher"), 120));
        book.setShelfLocation(ValidationUtil.optionalTrimmed(JsonUtil.getString(body, "shelfLocation"), 40));

        Integer publishYear = JsonUtil.getInteger(body, "publishYear");
        if (publishYear != null) {
            ValidationUtil.requireIntRange(publishYear, "Publish year", 1400, 2100);
        }
        book.setPublishYear(publishYear);

        int totalCopies = ValidationUtil.requireIntRange(
                JsonUtil.getInteger(body, "totalCopies"), "Total copies", 0, 10000);
        book.setTotalCopies(totalCopies);
        return book;
    }
}

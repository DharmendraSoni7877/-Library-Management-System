import { api } from "./api.js";
import {
    closeModal,
    confirmDialog,
    debounce,
    escapeHtml,
    exportToCsv,
    openModal,
    renderPagination,
    showToast
} from "./ui.js";

const VIEW_META = {
    dashboard: {
        title: "Dashboard",
        subtitle: "Real-time overview of collection, members & circulation"
    },
    books: {
        title: "Books Catalog",
        subtitle: "Create, update, search, sort and manage library inventory"
    },
    members: {
        title: "Members Directory",
        subtitle: "Manage student, faculty & public memberships and loan quotas"
    },
    circulation: {
        title: "Issue & Return",
        subtitle: "Transactional book checkouts, returns & automatic fine calculation"
    }
};

const state = {
    activeView: "dashboard",
    finePerDay: 10,
    defaultLoanDays: 14,
    books: {
        search: "",
        category: "All",
        availability: "all",
        sortBy: "bookId",
        sortDir: "desc",
        page: 1,
        pageSize: 8,
        items: [],
        selectedIds: new Set(),
        abort: null
    },
    members: {
        search: "",
        memberType: "All",
        status: "All",
        sortBy: "memberId",
        sortDir: "desc",
        page: 1,
        pageSize: 8,
        items: [],
        abort: null
    },
    borrows: {
        search: "",
        status: "all",
        page: 1,
        pageSize: 10,
        items: [],
        abort: null
    }
};

// =========================================================================
// Initialization
// =========================================================================

document.addEventListener("DOMContentLoaded", () => {
    initTheme();
    initNavigation();
    initModals();
    initBookHandlers();
    initMemberHandlers();
    initCirculationHandlers();
    initKeyboardShortcuts();

    checkHealth();
    const initialHash = window.location.hash.replace("#", "");
    switchView(VIEW_META[initialHash] ? initialHash : "dashboard");
});

function initTheme() {
    const saved = localStorage.getItem("lms_theme") || "light";
    applyTheme(saved);
    document.getElementById("themeToggleBtn").addEventListener("click", () => {
        const next = document.documentElement.getAttribute("data-theme") === "dark" ? "light" : "dark";
        applyTheme(next);
        localStorage.setItem("lms_theme", next);
    });
}

function applyTheme(theme) {
    document.documentElement.setAttribute("data-theme", theme);
    document.getElementById("themeIconSun").hidden = theme === "dark";
    document.getElementById("themeIconMoon").hidden = theme !== "dark";
}

function initNavigation() {
    const sidebar = document.getElementById("sidebar");
    const backdrop = document.getElementById("sidebarBackdrop");

    const closeSidebar = () => {
        sidebar.classList.remove("open");
        backdrop.hidden = true;
    };

    document.getElementById("menuToggleBtn").addEventListener("click", () => {
        sidebar.classList.toggle("open");
        backdrop.hidden = !sidebar.classList.contains("open");
    });

    backdrop.addEventListener("click", closeSidebar);

    document.querySelectorAll(".nav-item[data-view]").forEach((btn) => {
        btn.addEventListener("click", () => {
            switchView(btn.dataset.view);
            closeSidebar();
        });
    });

    document.querySelectorAll("[data-goto]").forEach((btn) => {
        btn.addEventListener("click", () => switchView(btn.dataset.goto));
    });

    document.getElementById("retryHealthBtn").addEventListener("click", () => {
        checkHealth().then((ok) => {
            if (ok) refreshActiveView();
        });
    });

    window.addEventListener("hashchange", () => {
        const view = window.location.hash.replace("#", "");
        if (VIEW_META[view] && view !== state.activeView) {
            switchView(view);
        }
    });
}

function switchView(viewName) {
    if (!VIEW_META[viewName]) return;
    state.activeView = viewName;
    if (window.location.hash !== `#${viewName}`) {
        history.replaceState(null, "", `#${viewName}`);
    }

    document.querySelectorAll(".nav-item[data-view]").forEach((btn) => {
        btn.classList.toggle("active", btn.dataset.view === viewName);
    });

    document.querySelectorAll(".view").forEach((sec) => {
        const match = sec.id === `view-${viewName}`;
        sec.hidden = !match;
        sec.classList.toggle("active", match);
    });

    document.getElementById("pageTitle").textContent = VIEW_META[viewName].title;
    document.getElementById("pageSubtitle").textContent = VIEW_META[viewName].subtitle;

    refreshActiveView();
}

function refreshActiveView() {
    if (state.activeView === "dashboard") return loadDashboard();
    if (state.activeView === "books") return loadBooks();
    if (state.activeView === "members") return loadMembers();
    if (state.activeView === "circulation") return loadCirculation();
}

function initModals() {
    document.querySelectorAll("[data-close-modal]").forEach((btn) => {
        btn.addEventListener("click", () => closeModal(btn.dataset.closeModal));
    });

    document.querySelectorAll(".modal-backdrop").forEach((backdrop) => {
        backdrop.addEventListener("click", (e) => {
            if (e.target === backdrop && backdrop.id !== "confirmModal") {
                backdrop.hidden = true;
            }
        });
    });

    document.addEventListener("keydown", (e) => {
        if (e.key === "Escape") {
            document.querySelectorAll(".modal-backdrop:not([hidden])").forEach((m) => {
                if (m.id !== "confirmModal") m.hidden = true;
            });
        }
    });
}

function initKeyboardShortcuts() {
    document.addEventListener("keydown", (e) => {
        if (e.key !== "/" || e.ctrlKey || e.metaKey || e.altKey) return;
        const tag = document.activeElement?.tagName;
        if (tag === "INPUT" || tag === "TEXTAREA" || tag === "SELECT") return;

        e.preventDefault();
        if (state.activeView === "books") document.getElementById("bookSearchInput").focus();
        else if (state.activeView === "members") document.getElementById("memberSearchInput").focus();
        else if (state.activeView === "circulation") document.getElementById("borrowSearchInput").focus();
        else {
            switchView("books");
            setTimeout(() => document.getElementById("bookSearchInput").focus(), 40);
        }
    });
}

// =========================================================================
// Health Check
// =========================================================================

async function checkHealth() {
    const card = document.getElementById("dbHealthCard");
    const title = document.getElementById("dbHealthTitle");
    const detail = document.getElementById("dbHealthDetail");
    const banner = document.getElementById("dbAlertBanner");
    const bannerMsg = document.getElementById("dbAlertMessage");

    try {
        const data = await api.health();
        card.className = "db-health up";
        title.textContent = "MySQL Connected";
        detail.textContent = `${data.database || "library_db"} (v${data.mysqlVersion || "8"})`;
        banner.hidden = true;

        if (data.finePerDay !== undefined) state.finePerDay = Number(data.finePerDay);
        if (data.defaultLoanDays !== undefined) {
            state.defaultLoanDays = Number(data.defaultLoanDays);
            const daysInput = document.getElementById("issueLoanDays");
            if (daysInput) {
                daysInput.value = state.defaultLoanDays;
                updateDuePreview();
            }
        }
        return true;
    } catch (err) {
        card.className = "db-health down";
        title.textContent = "MySQL Disconnected";
        detail.textContent = "Check db.properties & MySQL";
        bannerMsg.textContent = err.message;
        banner.hidden = false;
        return false;
    }
}

// =========================================================================
// Dashboard
// =========================================================================

async function loadDashboard() {
    try {
        const d = await api.dashboard();
        document.getElementById("kpiTotalTitles").textContent = d.totalTitles ?? 0;
        document.getElementById("kpiTotalCopies").textContent = `${d.totalCopies ?? 0} total copies`;
        document.getElementById("kpiAvailableCopies").textContent = d.availableCopies ?? 0;

        const totalCopies = Number(d.totalCopies || 0);
        const avail = Number(d.availableCopies || 0);
        const pct = totalCopies > 0 ? Math.round(((totalCopies - avail) / totalCopies) * 100) : 0;
        document.getElementById("kpiUtilization").textContent = `${pct}% currently issued`;

        document.getElementById("kpiActiveMembers").textContent = d.activeMembers ?? 0;
        document.getElementById("kpiTotalMembers").textContent = `${d.totalMembers ?? 0} registered total`;

        document.getElementById("kpiActiveLoans").textContent = d.activeLoans ?? 0;
        document.getElementById("kpiOverdueLoans").textContent = `${d.overdueLoans ?? 0} overdue`;

        renderCategoryBars(d.categoryBreakdown || []);
        renderRecentActivity(d.recentActivity || []);
    } catch (err) {
        showToast(err.message, "error");
    }
}

function renderCategoryBars(categories) {
    const container = document.getElementById("categoryBars");
    if (!categories.length) {
        container.innerHTML = `<div class="empty-state">No books in catalog yet.</div>`;
        return;
    }
    const maxCopies = Math.max(...categories.map((c) => Number(c.copyCount || 0)), 1);

    container.innerHTML = categories.map((cat) => {
        const widthPct = Math.max(6, Math.round((Number(cat.copyCount) / maxCopies) * 100));
        return `
            <div class="cat-row" data-cat="${escapeHtml(cat.category)}">
                <div class="cat-meta">
                    <strong>${escapeHtml(cat.category)}</strong>
                    <span>${cat.titleCount} title(s) &bull; ${cat.copyCount} copies</span>
                </div>
                <div class="cat-track">
                    <div class="cat-fill" style="width:${widthPct}%"></div>
                </div>
            </div>
        `;
    }).join("");

    container.querySelectorAll(".cat-row").forEach((row) => {
        row.addEventListener("click", () => {
            state.books.category = row.dataset.cat;
            state.books.page = 1;
            switchView("books");
        });
    });
}

function renderRecentActivity(rows) {
    const tbody = document.getElementById("recentActivityBody");
    if (!rows.length) {
        tbody.innerHTML = `<tr><td colspan="4" class="empty-state">No circulation activity recorded yet.</td></tr>`;
        return;
    }

    tbody.innerHTML = rows.map((r) => {
        const isOverdue = r.status === "Issued" && Number(r.overdueDays) > 0;
        const badgeClass = r.status === "Returned"
            ? "badge-success"
            : (isOverdue ? "badge-danger" : "badge-info");
        const badgeText = isOverdue ? `Overdue (${r.overdueDays}d)` : r.status;
        return `
            <tr>
                <td><span class="cell-primary">${escapeHtml(r.bookTitle)}</span></td>
                <td>${escapeHtml(r.memberName)} <span class="cell-sub">${escapeHtml(r.membershipCode)}</span></td>
                <td>${escapeHtml(r.dueDate)}</td>
                <td><span class="badge ${badgeClass}">${escapeHtml(badgeText)}</span></td>
            </tr>
        `;
    }).join("");
}

// =========================================================================
// Books CRUD
// =========================================================================

function initBookHandlers() {
    document.getElementById("quickAddBookBtn").addEventListener("click", () => openBookModal(null));
    document.getElementById("addBookBtn").addEventListener("click", () => openBookModal(null));

    const searchInput = document.getElementById("bookSearchInput");
    searchInput.addEventListener("input", debounce(() => {
        state.books.search = searchInput.value.trim();
        state.books.page = 1;
        loadBooks();
    }, 250));

    document.getElementById("bookCategoryFilter").addEventListener("change", (e) => {
        state.books.category = e.target.value;
        state.books.page = 1;
        loadBooks();
    });

    document.getElementById("bookAvailabilityFilter").addEventListener("change", (e) => {
        state.books.availability = e.target.value;
        state.books.page = 1;
        loadBooks();
    });

    document.getElementById("bookPageSize").addEventListener("change", (e) => {
        state.books.pageSize = Number(e.target.value);
        state.books.page = 1;
        loadBooks();
    });

    document.querySelectorAll("[data-sort-book]").forEach((btn) => {
        btn.addEventListener("click", () => {
            const col = btn.dataset.sortBook;
            if (state.books.sortBy === col) {
                state.books.sortDir = state.books.sortDir === "asc" ? "desc" : "asc";
            } else {
                state.books.sortBy = col;
                state.books.sortDir = "asc";
            }
            loadBooks();
        });
    });

    document.getElementById("selectAllBooks").addEventListener("change", (e) => {
        if (e.target.checked) {
            state.books.items.forEach((b) => state.books.selectedIds.add(b.bookId));
        } else {
            state.books.items.forEach((b) => state.books.selectedIds.delete(b.bookId));
        }
        renderBooksSelectionUI();
    });

    document.getElementById("clearBookSelectionBtn").addEventListener("click", () => {
        state.books.selectedIds.clear();
        renderBooksSelectionUI();
    });

    document.getElementById("bulkDeleteBooksBtn").addEventListener("click", async () => {
        const ids = Array.from(state.books.selectedIds);
        if (!ids.length) return;
        const ok = await confirmDialog({
            title: "Delete Selected Books",
            message: `Are you sure you want to delete ${ids.length} selected book(s)? Books with circulation history cannot be deleted.`,
            confirmLabel: `Delete (${ids.length})`
        });
        if (!ok) return;

        try {
            const res = await api.bulkDeleteBooks(ids);
            state.books.selectedIds.clear();
            showToast(`Deleted ${res.deleted} book(s).`, "success");
            loadBooks();
        } catch (err) {
            showToast(err.message, "error");
        }
    });

    document.getElementById("exportBooksCsvBtn").addEventListener("click", () => {
        exportToCsv("library_books.csv", [
            { key: "bookId", label: "ID" },
            { key: "isbn", label: "ISBN" },
            { key: "title", label: "Title" },
            { key: "author", label: "Author" },
            { key: "category", label: "Category" },
            { key: "publisher", label: "Publisher" },
            { key: "publishYear", label: "Year" },
            { key: "shelfLocation", label: "Shelf" },
            { key: "availableCopies", label: "Available" },
            { key: "totalCopies", label: "Total" }
        ], state.books.items);
    });

    document.getElementById("bookForm").addEventListener("submit", handleBookSubmit);
}

async function loadBooks() {
    if (state.books.abort) state.books.abort.abort();
    state.books.abort = new AbortController();

    try {
        const data = await api.listBooks({
            search: state.books.search,
            category: state.books.category,
            availability: state.books.availability,
            sortBy: state.books.sortBy,
            sortDir: state.books.sortDir,
            page: state.books.page,
            pageSize: state.books.pageSize
        }, state.books.abort.signal);

        state.books.items = data.items || [];
        populateCategoryDropdown(data.categories || []);
        updateSortIndicators("[data-sort-book]", state.books.sortBy, state.books.sortDir);
        renderBooksTable();
        renderPagination(document.getElementById("booksPagination"), data, (p) => {
            state.books.page = p;
            loadBooks();
        });
    } catch (err) {
        if (err.name !== "AbortError") showToast(err.message, "error");
    }
}

function populateCategoryDropdown(categories) {
    const select = document.getElementById("bookCategoryFilter");
    const current = state.books.category;
    const options = ["All", ...categories];
    select.innerHTML = options.map((cat) =>
        `<option value="${escapeHtml(cat)}">${cat === "All" ? "All Categories" : escapeHtml(cat)}</option>`
    ).join("");
    select.value = options.includes(current) ? current : "All";
}

function renderBooksTable() {
    const tbody = document.getElementById("booksTableBody");
    const items = state.books.items;

    if (!items.length) {
        tbody.innerHTML = `<tr><td colspan="8" class="empty-state">No books match your filters. Try adjusting your search or add a new book.</td></tr>`;
        renderBooksSelectionUI();
        return;
    }

    tbody.innerHTML = items.map((book) => {
        const checked = state.books.selectedIds.has(book.bookId) ? "checked" : "";
        const availClass = book.availableCopies === 0
            ? "badge-danger"
            : (book.availableCopies <= 1 ? "badge-warning" : "badge-success");
        return `
            <tr>
                <td class="col-check">
                    <input type="checkbox" class="book-row-check" data-id="${book.bookId}" ${checked} aria-label="Select ${escapeHtml(book.title)}">
                </td>
                <td>
                    <span class="cell-primary">${escapeHtml(book.title)}</span>
                    <span class="cell-sub">${escapeHtml(book.isbn)}</span>
                </td>
                <td>
                    <span>${escapeHtml(book.author)}</span>
                    ${book.publisher ? `<span class="cell-sub">${escapeHtml(book.publisher)}</span>` : ""}
                </td>
                <td><span class="badge badge-neutral">${escapeHtml(book.category)}</span></td>
                <td><code>${escapeHtml(book.shelfLocation || "—")}</code></td>
                <td>${book.publishYear ?? "—"}</td>
                <td>
                    <span class="badge ${availClass}">${book.availableCopies} / ${book.totalCopies} avail</span>
                </td>
                <td class="col-actions">
                    <div class="row-actions">
                        <button type="button" class="btn btn-sm btn-secondary" data-edit-book="${book.bookId}">Edit</button>
                        <button type="button" class="btn btn-sm btn-danger" data-delete-book="${book.bookId}">Delete</button>
                    </div>
                </td>
            </tr>
        `;
    }).join("");

    tbody.querySelectorAll(".book-row-check").forEach((cb) => {
        cb.addEventListener("change", () => {
            const id = Number(cb.dataset.id);
            if (cb.checked) state.books.selectedIds.add(id);
            else state.books.selectedIds.delete(id);
            renderBooksSelectionUI();
        });
    });

    tbody.querySelectorAll("[data-edit-book]").forEach((btn) => {
        btn.addEventListener("click", () => {
            const book = state.books.items.find((b) => b.bookId === Number(btn.dataset.editBook));
            if (book) openBookModal(book);
        });
    });

    tbody.querySelectorAll("[data-delete-book]").forEach((btn) => {
        btn.addEventListener("click", () => handleDeleteBook(Number(btn.dataset.deleteBook)));
    });

    renderBooksSelectionUI();
}

function renderBooksSelectionUI() {
    const count = state.books.selectedIds.size;
    const bulkBar = document.getElementById("booksBulkBar");
    bulkBar.hidden = count === 0;
    document.getElementById("booksSelectedCount").textContent = `${count} book(s) selected`;

    const allOnPageChecked = state.books.items.length > 0 &&
        state.books.items.every((b) => state.books.selectedIds.has(b.bookId));
    document.getElementById("selectAllBooks").checked = allOnPageChecked;

    document.querySelectorAll(".book-row-check").forEach((cb) => {
        cb.checked = state.books.selectedIds.has(Number(cb.dataset.id));
    });
}

function openBookModal(book) {
    const isEdit = Boolean(book);
    document.getElementById("bookModalTitle").textContent = isEdit ? "Edit Book" : "Add New Book";
    document.getElementById("saveBookBtn").textContent = isEdit ? "Update Book" : "Add Book";
    document.getElementById("bookIdInput").value = book ? book.bookId : "";
    document.getElementById("bookIsbnInput").value = book ? book.isbn : "";
    document.getElementById("bookTitleInput").value = book ? book.title : "";
    document.getElementById("bookAuthorInput").value = book ? book.author : "";
    document.getElementById("bookCategoryInput").value = book ? book.category : "";
    document.getElementById("bookPublisherInput").value = book ? (book.publisher || "") : "";
    document.getElementById("bookYearInput").value = book?.publishYear ?? "";
    document.getElementById("bookShelfInput").value = book ? (book.shelfLocation || "") : "";
    document.getElementById("bookCopiesInput").value = book ? book.totalCopies : 1;

    const hint = document.getElementById("bookFormHint");
    if (isEdit && book.issuedCopies > 0) {
        hint.textContent = `${book.issuedCopies} copy/copies are currently issued. Total copies cannot be set below ${book.issuedCopies}.`;
        hint.hidden = false;
    } else {
        hint.hidden = true;
    }
    openModal("bookModal");
}

async function handleBookSubmit(e) {
    e.preventDefault();
    const id = document.getElementById("bookIdInput").value;
    const yearRaw = document.getElementById("bookYearInput").value.trim();

    const payload = {
        isbn: document.getElementById("bookIsbnInput").value.trim(),
        title: document.getElementById("bookTitleInput").value.trim(),
        author: document.getElementById("bookAuthorInput").value.trim(),
        category: document.getElementById("bookCategoryInput").value.trim(),
        publisher: document.getElementById("bookPublisherInput").value.trim(),
        publishYear: yearRaw ? Number(yearRaw) : null,
        shelfLocation: document.getElementById("bookShelfInput").value.trim(),
        totalCopies: Number(document.getElementById("bookCopiesInput").value)
    };

    const btn = document.getElementById("saveBookBtn");
    btn.disabled = true;
    try {
        if (id) {
            await api.updateBook(Number(id), payload);
            showToast("Book updated successfully.", "success");
        } else {
            await api.createBook(payload);
            showToast("Book added to catalog.", "success");
        }
        closeModal("bookModal");
        refreshActiveView();
    } catch (err) {
        showToast(err.message, "error");
    } finally {
        btn.disabled = false;
    }
}

async function handleDeleteBook(bookId) {
    const book = state.books.items.find((b) => b.bookId === bookId);
    const ok = await confirmDialog({
        title: "Delete Book",
        message: `Delete "${book?.title || "this book"}" permanently from the catalog?`,
        confirmLabel: "Delete Book"
    });
    if (!ok) return;

    try {
        await api.deleteBook(bookId);
        state.books.selectedIds.delete(bookId);
        showToast("Book deleted.", "success");
        loadBooks();
    } catch (err) {
        showToast(err.message, "error");
    }
}

// =========================================================================
// Members CRUD
// =========================================================================

function initMemberHandlers() {
    document.getElementById("quickAddMemberBtn").addEventListener("click", () => openMemberModal(null));
    document.getElementById("addMemberBtn").addEventListener("click", () => openMemberModal(null));

    const searchInput = document.getElementById("memberSearchInput");
    searchInput.addEventListener("input", debounce(() => {
        state.members.search = searchInput.value.trim();
        state.members.page = 1;
        loadMembers();
    }, 250));

    document.getElementById("memberTypeFilter").addEventListener("change", (e) => {
        state.members.memberType = e.target.value;
        state.members.page = 1;
        loadMembers();
    });

    document.getElementById("memberStatusFilter").addEventListener("change", (e) => {
        state.members.status = e.target.value;
        state.members.page = 1;
        loadMembers();
    });

    document.getElementById("memberPageSize").addEventListener("change", (e) => {
        state.members.pageSize = Number(e.target.value);
        state.members.page = 1;
        loadMembers();
    });

    document.querySelectorAll("[data-sort-member]").forEach((btn) => {
        btn.addEventListener("click", () => {
            const col = btn.dataset.sortMember;
            if (state.members.sortBy === col) {
                state.members.sortDir = state.members.sortDir === "asc" ? "desc" : "asc";
            } else {
                state.members.sortBy = col;
                state.members.sortDir = "asc";
            }
            loadMembers();
        });
    });

    // Smart default loan quota when creating a new member
    document.getElementById("memberTypeInput").addEventListener("change", (e) => {
        if (document.getElementById("memberIdInput").value) return;
        const defaults = { Faculty: 8, Student: 4, Public: 3 };
        document.getElementById("memberMaxBooksInput").value = defaults[e.target.value] ?? 3;
    });

    document.getElementById("exportMembersCsvBtn").addEventListener("click", () => {
        exportToCsv("library_members.csv", [
            { key: "memberId", label: "ID" },
            { key: "membershipCode", label: "Membership Code" },
            { key: "fullName", label: "Full Name" },
            { key: "email", label: "Email" },
            { key: "phone", label: "Phone" },
            { key: "memberType", label: "Type" },
            { key: "status", label: "Status" },
            { key: "activeLoans", label: "Active Loans" },
            { key: "maxBooks", label: "Max Books" },
            { key: "joinedDate", label: "Joined Date" }
        ], state.members.items);
    });

    document.getElementById("memberForm").addEventListener("submit", handleMemberSubmit);
}

async function loadMembers() {
    if (state.members.abort) state.members.abort.abort();
    state.members.abort = new AbortController();

    try {
        const data = await api.listMembers({
            search: state.members.search,
            memberType: state.members.memberType,
            status: state.members.status,
            sortBy: state.members.sortBy,
            sortDir: state.members.sortDir,
            page: state.members.page,
            pageSize: state.members.pageSize
        }, state.members.abort.signal);

        state.members.items = data.items || [];
        updateSortIndicators("[data-sort-member]", state.members.sortBy, state.members.sortDir);
        renderMembersTable();
        renderPagination(document.getElementById("membersPagination"), data, (p) => {
            state.members.page = p;
            loadMembers();
        });
    } catch (err) {
        if (err.name !== "AbortError") showToast(err.message, "error");
    }
}

function renderMembersTable() {
    const tbody = document.getElementById("membersTableBody");
    const items = state.members.items;

    if (!items.length) {
        tbody.innerHTML = `<tr><td colspan="8" class="empty-state">No members match your filters.</td></tr>`;
        return;
    }

    tbody.innerHTML = items.map((m) => {
        const statusBadge = m.status === "Active"
            ? "badge-success"
            : (m.status === "Suspended" ? "badge-danger" : "badge-neutral");
        const quotaPct = Math.min(100, Math.round((m.activeLoans / Math.max(1, m.maxBooks)) * 100));
        return `
            <tr>
                <td><code>${escapeHtml(m.membershipCode)}</code></td>
                <td><span class="cell-primary">${escapeHtml(m.fullName)}</span></td>
                <td>
                    <span>${escapeHtml(m.email)}</span>
                    <span class="cell-sub">${escapeHtml(m.phone)}</span>
                </td>
                <td><span class="badge badge-info">${escapeHtml(m.memberType)}</span></td>
                <td>
                    <span>${m.activeLoans} / ${m.maxBooks} books</span>
                    <div class="quota-bar"><div class="quota-fill ${m.activeLoans >= m.maxBooks ? "full" : ""}" style="width:${quotaPct}%"></div></div>
                </td>
                <td><span class="badge ${statusBadge}">${escapeHtml(m.status)}</span></td>
                <td>${escapeHtml(m.joinedDate)}</td>
                <td class="col-actions">
                    <div class="row-actions">
                        <button type="button" class="btn btn-sm btn-secondary" data-edit-member="${m.memberId}">Edit</button>
                        <button type="button" class="btn btn-sm btn-danger" data-delete-member="${m.memberId}">Delete</button>
                    </div>
                </td>
            </tr>
        `;
    }).join("");

    tbody.querySelectorAll("[data-edit-member]").forEach((btn) => {
        btn.addEventListener("click", () => {
            const m = state.members.items.find((x) => x.memberId === Number(btn.dataset.editMember));
            if (m) openMemberModal(m);
        });
    });

    tbody.querySelectorAll("[data-delete-member]").forEach((btn) => {
        btn.addEventListener("click", () => handleDeleteMember(Number(btn.dataset.deleteMember)));
    });
}

function openMemberModal(member) {
    const isEdit = Boolean(member);
    document.getElementById("memberModalTitle").textContent = isEdit ? "Edit Member" : "Add New Member";
    document.getElementById("saveMemberBtn").textContent = isEdit ? "Update Member" : "Add Member";
    document.getElementById("memberIdInput").value = member ? member.memberId : "";
    document.getElementById("memberNameInput").value = member ? member.fullName : "";
    document.getElementById("memberCodeInput").value = member ? member.membershipCode : "";
    document.getElementById("memberEmailInput").value = member ? member.email : "";
    document.getElementById("memberPhoneInput").value = member ? member.phone : "";
    document.getElementById("memberTypeInput").value = member ? member.memberType : "Student";
    document.getElementById("memberStatusInput").value = member ? member.status : "Active";
    document.getElementById("memberMaxBooksInput").value = member ? member.maxBooks : 4;
    document.getElementById("memberJoinedInput").value = member
        ? member.joinedDate
        : new Date().toISOString().slice(0, 10);

    openModal("memberModal");
}

async function handleMemberSubmit(e) {
    e.preventDefault();
    const id = document.getElementById("memberIdInput").value;
    const payload = {
        membershipCode: document.getElementById("memberCodeInput").value.trim(),
        fullName: document.getElementById("memberNameInput").value.trim(),
        email: document.getElementById("memberEmailInput").value.trim(),
        phone: document.getElementById("memberPhoneInput").value.trim(),
        memberType: document.getElementById("memberTypeInput").value,
        status: document.getElementById("memberStatusInput").value,
        maxBooks: Number(document.getElementById("memberMaxBooksInput").value),
        joinedDate: document.getElementById("memberJoinedInput").value
    };

    const btn = document.getElementById("saveMemberBtn");
    btn.disabled = true;
    try {
        if (id) {
            await api.updateMember(Number(id), payload);
            showToast("Member updated successfully.", "success");
        } else {
            await api.createMember(payload);
            showToast("Member registered successfully.", "success");
        }
        closeModal("memberModal");
        refreshActiveView();
    } catch (err) {
        showToast(err.message, "error");
    } finally {
        btn.disabled = false;
    }
}

async function handleDeleteMember(memberId) {
    const member = state.members.items.find((m) => m.memberId === memberId);
    const ok = await confirmDialog({
        title: "Delete Member",
        message: `Remove "${member?.fullName || "this member"}" permanently?`,
        confirmLabel: "Delete Member"
    });
    if (!ok) return;

    try {
        await api.deleteMember(memberId);
        showToast("Member deleted.", "success");
        loadMembers();
    } catch (err) {
        showToast(err.message, "error");
    }
}

// =========================================================================
// Issue & Return (Circulation)
// =========================================================================

function initCirculationHandlers() {
    document.getElementById("issueLoanDays").addEventListener("input", updateDuePreview);
    updateDuePreview();

    document.getElementById("issueBookForm").addEventListener("submit", handleIssueBook);

    document.querySelectorAll("[data-borrow-status]").forEach((tab) => {
        tab.addEventListener("click", () => {
            document.querySelectorAll("[data-borrow-status]").forEach((t) => t.classList.remove("active"));
            tab.classList.add("active");
            state.borrows.status = tab.dataset.borrowStatus;
            state.borrows.page = 1;
            loadBorrowsTable();
        });
    });

    const borrowSearch = document.getElementById("borrowSearchInput");
    borrowSearch.addEventListener("input", debounce(() => {
        state.borrows.search = borrowSearch.value.trim();
        state.borrows.page = 1;
        loadBorrowsTable();
    }, 250));
}

function updateDuePreview() {
    const days = Number(document.getElementById("issueLoanDays").value || 14);
    const due = new Date();
    due.setDate(due.getDate() + (Number.isFinite(days) && days > 0 ? days : 14));
    document.getElementById("issueDuePreview").value = due.toISOString().slice(0, 10);
}

async function loadCirculation() {
    await Promise.all([loadIssueDropdowns(), loadBorrowsTable()]);
}

async function loadIssueDropdowns() {
    try {
        const [booksData, membersData] = await Promise.all([
            api.listBooks({ availability: "available", sortBy: "title", sortDir: "asc", page: 1, pageSize: 100 }),
            api.listMembers({ status: "Active", sortBy: "fullName", sortDir: "asc", page: 1, pageSize: 100 })
        ]);

        const bookSel = document.getElementById("issueBookSelect");
        const books = booksData.items || [];
        bookSel.innerHTML = `<option value="">Select an available book…</option>` + books.map((b) =>
            `<option value="${b.bookId}">${escapeHtml(b.title)} — ${escapeHtml(b.author)} (${b.availableCopies} avail)</option>`
        ).join("");

        const memberSel = document.getElementById("issueMemberSelect");
        const members = membersData.items || [];
        memberSel.innerHTML = `<option value="">Select an active member…</option>` + members.map((m) => {
            const full = m.activeLoans >= m.maxBooks;
            return `<option value="${m.memberId}" ${full ? "disabled" : ""}>${escapeHtml(m.fullName)} (${escapeHtml(m.membershipCode)}) — ${m.activeLoans}/${m.maxBooks}</option>`;
        }).join("");
    } catch (err) {
        showToast(err.message, "error");
    }
}

async function loadBorrowsTable() {
    if (state.borrows.abort) state.borrows.abort.abort();
    state.borrows.abort = new AbortController();

    try {
        const data = await api.listBorrows({
            search: state.borrows.search,
            status: state.borrows.status,
            page: state.borrows.page,
            pageSize: state.borrows.pageSize
        }, state.borrows.abort.signal);

        if (data.finePerDay !== undefined) state.finePerDay = Number(data.finePerDay);
        state.borrows.items = data.items || [];
        renderBorrowsTable();
        renderPagination(document.getElementById("borrowsPagination"), data, (p) => {
            state.borrows.page = p;
            loadBorrowsTable();
        });
    } catch (err) {
        if (err.name !== "AbortError") showToast(err.message, "error");
    }
}

function renderBorrowsTable() {
    const tbody = document.getElementById("borrowsTableBody");
    const items = state.borrows.items;

    if (!items.length) {
        tbody.innerHTML = `<tr><td colspan="6" class="empty-state">No circulation records found.</td></tr>`;
        return;
    }

    tbody.innerHTML = items.map((r) => {
        const isIssued = r.status === "Issued";
        const isOverdue = isIssued && Number(r.overdueDays) > 0;
        const badgeClass = !isIssued ? "badge-success" : (isOverdue ? "badge-danger" : "badge-info");
        const badgeText = !isIssued
            ? `Returned (${r.returnDate})`
            : (isOverdue ? `Overdue ${r.overdueDays}d` : "Issued");

        const estFine = isIssued ? Number(r.overdueDays) * state.finePerDay : Number(r.fineAmount || 0);
        const fineLabel = estFine > 0 ? `${estFine.toFixed(2)}` : "0.00";

        return `
            <tr>
                <td>
                    <span class="cell-primary">${escapeHtml(r.bookTitle)}</span>
                    <span class="cell-sub">${escapeHtml(r.bookIsbn)}</span>
                </td>
                <td>
                    <span>${escapeHtml(r.memberName)}</span>
                    <span class="cell-sub">${escapeHtml(r.membershipCode)}</span>
                </td>
                <td>
                    <span>Issued: ${escapeHtml(r.issueDate)}</span>
                    <span class="cell-sub">Due: ${escapeHtml(r.dueDate)}</span>
                </td>
                <td><span class="badge ${badgeClass}">${escapeHtml(badgeText)}</span></td>
                <td>${fineLabel}${isIssued && isOverdue ? " (est.)" : ""}</td>
                <td class="col-actions">
                    ${isIssued
                        ? `<button type="button" class="btn btn-sm btn-primary" data-return-id="${r.recordId}">Return Book</button>`
                        : `<span class="badge badge-neutral">Closed</span>`}
                </td>
            </tr>
        `;
    }).join("");

    tbody.querySelectorAll("[data-return-id]").forEach((btn) => {
        btn.addEventListener("click", () => handleReturnBook(Number(btn.dataset.returnId)));
    });
}

async function handleIssueBook(e) {
    e.preventDefault();
    const bookId = Number(document.getElementById("issueBookSelect").value);
    const memberId = Number(document.getElementById("issueMemberSelect").value);
    const loanDays = Number(document.getElementById("issueLoanDays").value);
    const notes = document.getElementById("issueNotes").value.trim();

    if (!bookId || !memberId) {
        showToast("Please select both a book and a member.", "warning");
        return;
    }

    const btn = document.getElementById("issueSubmitBtn");
    btn.disabled = true;
    try {
        await api.issueBook({ bookId, memberId, loanDays, notes });
        showToast("Book issued successfully.", "success");
        document.getElementById("issueNotes").value = "";
        await loadCirculation();
    } catch (err) {
        showToast(err.message, "error");
    } finally {
        btn.disabled = false;
    }
}

async function handleReturnBook(recordId) {
    const record = state.borrows.items.find((r) => r.recordId === recordId);
    const overdueDays = Number(record?.overdueDays || 0);
    const estFine = (overdueDays * state.finePerDay).toFixed(2);
    const fineNote = overdueDays > 0
        ? ` This book is ${overdueDays} day(s) overdue; calculated fine: ${estFine}.`
        : "";

    const ok = await confirmDialog({
        title: "Confirm Book Return",
        message: `Mark "${record?.bookTitle || "book"}" as returned by ${record?.memberName || "member"}?${fineNote}`,
        confirmLabel: "Return Book"
    });
    if (!ok) return;

    try {
        const res = await api.returnBook(recordId);
        const fineMsg = Number(res.fineAmount || 0) > 0 ? ` Fine recorded: ${Number(res.fineAmount).toFixed(2)}.` : "";
        showToast(`Book returned.${fineMsg}`, "success");
        await loadCirculation();
    } catch (err) {
        showToast(err.message, "error");
    }
}

// =========================================================================
// Shared UI Helpers
// =========================================================================

function updateSortIndicators(selector, activeCol, dir) {
    document.querySelectorAll(selector).forEach((btn) => {
        const key = btn.dataset.sortBook || btn.dataset.sortMember;
        const ind = btn.querySelector(".sort-ind");
        if (!ind) return;
        ind.textContent = key === activeCol ? (dir === "asc" ? "▲" : "▼") : "";
    });
}

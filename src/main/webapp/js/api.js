/**
 * Context-path-safe API client for Tomcat 10.1 deployments.
 * Works seamlessly whether deployed at /LibraryManagementSystem or /.
 */

const BASE_PATH = window.location.pathname
    .replace(/\/index\.html$/i, "")
    .replace(/\/$/, "");

function apiUrl(path) {
    const clean = path.startsWith("/") ? path : `/${path}`;
    return `${BASE_PATH}${clean}`;
}

async function request(path, options = {}) {
    const { method = "GET", body = null, signal = null } = options;
    const headers = { Accept: "application/json" };
    const fetchOpts = { method, headers, signal };

    if (body !== null) {
        headers["Content-Type"] = "application/json";
        fetchOpts.body = JSON.stringify(body);
    }

    const res = await fetch(apiUrl(path), fetchOpts);
    const text = await res.text();
    let data = null;
    if (text) {
        try {
            data = JSON.parse(text);
        } catch {
            data = { error: text };
        }
    }

    if (!res.ok) {
        const message = data?.error || `Request failed (${res.status})`;
        const err = new Error(message);
        err.status = res.status;
        err.payload = data;
        throw err;
    }
    return data;
}

function buildQuery(params) {
    const qs = new URLSearchParams();
    for (const [k, v] of Object.entries(params)) {
        if (v !== undefined && v !== null && String(v).trim() !== "") {
            qs.set(k, String(v));
        }
    }
    const str = qs.toString();
    return str ? `?${str}` : "";
}

export const api = {
    health: () => request("/api/health"),
    dashboard: () => request("/api/dashboard"),

    // Books CRUD
    listBooks: (params = {}, signal = null) =>
        request(`/api/books${buildQuery(params)}`, { signal }),
    getBook: (id) => request(`/api/books/${id}`),
    createBook: (payload) => request("/api/books", { method: "POST", body: payload }),
    updateBook: (id, payload) => request(`/api/books/${id}`, { method: "PUT", body: payload }),
    deleteBook: (id) => request(`/api/books/${id}`, { method: "DELETE" }),
    bulkDeleteBooks: (ids) => request("/api/books/bulk-delete", { method: "POST", body: { ids } }),

    // Members CRUD
    listMembers: (params = {}, signal = null) =>
        request(`/api/members${buildQuery(params)}`, { signal }),
    getMember: (id) => request(`/api/members/${id}`),
    createMember: (payload) => request("/api/members", { method: "POST", body: payload }),
    updateMember: (id, payload) => request(`/api/members/${id}`, { method: "PUT", body: payload }),
    deleteMember: (id) => request(`/api/members/${id}`, { method: "DELETE" }),

    // Circulation
    listBorrows: (params = {}, signal = null) =>
        request(`/api/borrows${buildQuery(params)}`, { signal }),
    issueBook: (payload) => request("/api/borrows/issue", { method: "POST", body: payload }),
    returnBook: (recordId) => request(`/api/borrows/${recordId}/return`, { method: "PUT" })
};

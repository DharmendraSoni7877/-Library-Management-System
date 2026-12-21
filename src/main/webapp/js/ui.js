/**
 * Reusable DOM, formatting, toast, modal, pagination, and CSV export helpers.
 */

const HTML_ESCAPE_MAP = {
    "&": "&amp;",
    "<": "&lt;",
    ">": "&gt;",
    '"': "&quot;",
    "'": "&#39;"
};

export function escapeHtml(value) {
    if (value === null || value === undefined) return "";
    return String(value).replace(/[&<>"']/g, (ch) => HTML_ESCAPE_MAP[ch]);
}

export function debounce(fn, delayMs = 250) {
    let timer = null;
    return (...args) => {
        clearTimeout(timer);
        timer = setTimeout(() => fn(...args), delayMs);
    };
}

export function showToast(message, type = "info", durationMs = 3400) {
    const stack = document.getElementById("toastStack");
    if (!stack) return;

    const toast = document.createElement("div");
    toast.className = `toast ${type}`;
    toast.textContent = message;
    stack.appendChild(toast);

    setTimeout(() => {
        toast.style.opacity = "0";
        toast.style.transition = "opacity 0.2s ease";
        setTimeout(() => toast.remove(), 220);
    }, durationMs);
}

export function openModal(modalId) {
    const modal = document.getElementById(modalId);
    if (!modal) return;
    modal.hidden = false;
    const firstInput = modal.querySelector("input:not([type='hidden']), select, button.btn-primary");
    if (firstInput) {
        setTimeout(() => firstInput.focus(), 20);
    }
}

export function closeModal(modalId) {
    const modal = document.getElementById(modalId);
    if (modal) modal.hidden = true;
}

export function confirmDialog({ title = "Confirm Action", message, confirmLabel = "Confirm" }) {
    return new Promise((resolve) => {
        const titleEl = document.getElementById("confirmModalTitle");
        const msgEl = document.getElementById("confirmModalMessage");
        const okBtn = document.getElementById("confirmModalOkBtn");
        const modal = document.getElementById("confirmModal");

        titleEl.textContent = title;
        msgEl.textContent = message;
        okBtn.textContent = confirmLabel;

        const cleanup = (result) => {
            okBtn.removeEventListener("click", onConfirm);
            modal.removeEventListener("click", onBackdrop);
            closeModal("confirmModal");
            resolve(result);
        };

        const onConfirm = () => cleanup(true);
        const onBackdrop = (e) => {
            if (e.target === modal || e.target.closest("[data-close-modal='confirmModal']")) {
                cleanup(false);
            }
        };

        okBtn.addEventListener("click", onConfirm);
        modal.addEventListener("click", onBackdrop);
        openModal("confirmModal");
    });
}

export function renderPagination(containerEl, { page, totalPages, total, pageSize }, onPageChange) {
    if (!containerEl) return;
    if (total === 0) {
        containerEl.innerHTML = "<span>Showing 0 records</span>";
        return;
    }

    const start = (page - 1) * pageSize + 1;
    const end = Math.min(total, page * pageSize);

    containerEl.innerHTML = `
        <span>Showing <strong>${start}–${end}</strong> of <strong>${total}</strong> records (Page ${page} of ${totalPages})</span>
        <div class="page-buttons">
            <button type="button" class="btn btn-sm btn-secondary" data-page="${page - 1}" ${page <= 1 ? "disabled" : ""}>&larr; Prev</button>
            <button type="button" class="btn btn-sm btn-secondary" data-page="${page + 1}" ${page >= totalPages ? "disabled" : ""}>Next &rarr;</button>
        </div>
    `;

    containerEl.querySelectorAll("button[data-page]").forEach((btn) => {
        btn.addEventListener("click", () => {
            const targetPage = Number(btn.dataset.page);
            if (targetPage >= 1 && targetPage <= totalPages) {
                onPageChange(targetPage);
            }
        });
    });
}

export function exportToCsv(filename, columns, rows) {
    if (!rows || rows.length === 0) {
        showToast("No records to export.", "warning");
        return;
    }
    const escapeCell = (val) => {
        const s = val === null || val === undefined ? "" : String(val);
        return `"${s.replace(/"/g, '""')}"`;
    };

    const headerLine = columns.map((c) => escapeCell(c.label)).join(",");
    const bodyLines = rows.map((row) =>
        columns.map((c) => escapeCell(row[c.key])).join(",")
    );
    const csvContent = [headerLine, ...bodyLines].join("\r\n");

    const blob = new Blob([csvContent], { type: "text/csv;charset=utf-8;" });
    const url = URL.createObjectURL(blob);
    const link = document.createElement("a");
    link.href = url;
    link.download = filename;
    document.body.appendChild(link);
    link.click();
    link.remove();
    URL.revokeObjectURL(url);
    showToast(`Exported ${rows.length} record(s) to ${filename}`, "success");
}

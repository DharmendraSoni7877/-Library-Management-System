package com.library.model;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Domain model representing a book circulation (issue/return) record.
 */
public class BorrowRecord {

    private int recordId;
    private int bookId;
    private String bookIsbn;
    private String bookTitle;
    private int memberId;
    private String membershipCode;
    private String memberName;
    private String issueDate;
    private String dueDate;
    private String returnDate;
    private String status;
    private BigDecimal fineAmount;
    private long overdueDays;
    private String notes;

    public int getRecordId() { return recordId; }
    public void setRecordId(int recordId) { this.recordId = recordId; }

    public int getBookId() { return bookId; }
    public void setBookId(int bookId) { this.bookId = bookId; }

    public String getBookIsbn() { return bookIsbn; }
    public void setBookIsbn(String bookIsbn) { this.bookIsbn = bookIsbn; }

    public String getBookTitle() { return bookTitle; }
    public void setBookTitle(String bookTitle) { this.bookTitle = bookTitle; }

    public int getMemberId() { return memberId; }
    public void setMemberId(int memberId) { this.memberId = memberId; }

    public String getMembershipCode() { return membershipCode; }
    public void setMembershipCode(String membershipCode) { this.membershipCode = membershipCode; }

    public String getMemberName() { return memberName; }
    public void setMemberName(String memberName) { this.memberName = memberName; }

    public String getIssueDate() { return issueDate; }
    public void setIssueDate(String issueDate) { this.issueDate = issueDate; }

    public String getDueDate() { return dueDate; }
    public void setDueDate(String dueDate) { this.dueDate = dueDate; }

    public String getReturnDate() { return returnDate; }
    public void setReturnDate(String returnDate) { this.returnDate = returnDate; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public BigDecimal getFineAmount() { return fineAmount; }
    public void setFineAmount(BigDecimal fineAmount) { this.fineAmount = fineAmount; }

    public long getOverdueDays() { return overdueDays; }
    public void setOverdueDays(long overdueDays) { this.overdueDays = overdueDays; }

    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }

    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("recordId", recordId);
        map.put("bookId", bookId);
        map.put("bookIsbn", bookIsbn);
        map.put("bookTitle", bookTitle);
        map.put("memberId", memberId);
        map.put("membershipCode", membershipCode);
        map.put("memberName", memberName);
        map.put("issueDate", issueDate);
        map.put("dueDate", dueDate);
        map.put("returnDate", returnDate);
        map.put("status", status);
        map.put("fineAmount", fineAmount != null ? fineAmount : BigDecimal.ZERO);
        map.put("overdueDays", overdueDays);
        map.put("notes", notes != null ? notes : "");
        return map;
    }
}

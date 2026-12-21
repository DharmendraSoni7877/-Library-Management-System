package com.library.model;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Domain model representing a registered library member.
 */
public class Member {

    private int memberId;
    private String membershipCode;
    private String fullName;
    private String email;
    private String phone;
    private String memberType;
    private String status;
    private int maxBooks;
    private String joinedDate;
    private int activeLoans;
    private String createdAt;
    private String updatedAt;

    public int getMemberId() { return memberId; }
    public void setMemberId(int memberId) { this.memberId = memberId; }

    public String getMembershipCode() { return membershipCode; }
    public void setMembershipCode(String membershipCode) { this.membershipCode = membershipCode; }

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }

    public String getMemberType() { return memberType; }
    public void setMemberType(String memberType) { this.memberType = memberType; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public int getMaxBooks() { return maxBooks; }
    public void setMaxBooks(int maxBooks) { this.maxBooks = maxBooks; }

    public String getJoinedDate() { return joinedDate; }
    public void setJoinedDate(String joinedDate) { this.joinedDate = joinedDate; }

    public int getActiveLoans() { return activeLoans; }
    public void setActiveLoans(int activeLoans) { this.activeLoans = activeLoans; }

    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }

    public String getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(String updatedAt) { this.updatedAt = updatedAt; }

    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("memberId", memberId);
        map.put("membershipCode", membershipCode);
        map.put("fullName", fullName);
        map.put("email", email);
        map.put("phone", phone);
        map.put("memberType", memberType);
        map.put("status", status);
        map.put("maxBooks", maxBooks);
        map.put("joinedDate", joinedDate);
        map.put("activeLoans", activeLoans);
        map.put("createdAt", createdAt);
        map.put("updatedAt", updatedAt);
        return map;
    }
}

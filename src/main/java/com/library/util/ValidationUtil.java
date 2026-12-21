package com.library.util;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Input validation and normalization helpers shared across servlets and DAOs.
 */
public final class ValidationUtil {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final Pattern ISBN_PATTERN =
            Pattern.compile("^[0-9Xx\\-\\s]{10,20}$");
    private static final Pattern PHONE_PATTERN =
            Pattern.compile("^[0-9+\\-()\\s]{7,25}$");

    private static final Set<String> MEMBER_TYPES = Set.of("Student", "Faculty", "Public");
    private static final Set<String> MEMBER_STATUSES = Set.of("Active", "Suspended", "Expired");

    private ValidationUtil() {
    }

    public static String requireNonBlank(String value, String fieldLabel, int maxLen) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(fieldLabel + " is required.");
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLen) {
            throw new ValidationException(fieldLabel + " must not exceed " + maxLen + " characters.");
        }
        return trimmed;
    }

    public static String optionalTrimmed(String value, int maxLen) {
        if (value == null) {
            return "";
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLen) {
            throw new ValidationException("Field value must not exceed " + maxLen + " characters.");
        }
        return trimmed;
    }

    public static String requireIsbn(String isbn) {
        String cleaned = requireNonBlank(isbn, "ISBN", 20);
        if (!ISBN_PATTERN.matcher(cleaned).matches()) {
            throw new ValidationException("ISBN must be 10-20 characters containing digits, hyphens, or X.");
        }
        return cleaned;
    }

    public static String requireEmail(String email) {
        String cleaned = requireNonBlank(email, "Email", 150);
        if (!EMAIL_PATTERN.matcher(cleaned).matches()) {
            throw new ValidationException("Please provide a valid email address.");
        }
        return cleaned.toLowerCase();
    }

    public static String requirePhone(String phone) {
        String cleaned = requireNonBlank(phone, "Phone", 25);
        if (!PHONE_PATTERN.matcher(cleaned).matches()) {
            throw new ValidationException("Please provide a valid phone number (7-25 characters).");
        }
        return cleaned;
    }

    public static String requireMemberType(String type) {
        String cleaned = requireNonBlank(type, "Member type", 20);
        if (!MEMBER_TYPES.contains(cleaned)) {
            throw new ValidationException("Member type must be one of: Student, Faculty, Public.");
        }
        return cleaned;
    }

    public static String requireMemberStatus(String status) {
        String cleaned = requireNonBlank(status, "Status", 20);
        if (!MEMBER_STATUSES.contains(cleaned)) {
            throw new ValidationException("Status must be one of: Active, Suspended, Expired.");
        }
        return cleaned;
    }

    public static int requireIntRange(Integer value, String fieldLabel, int min, int max) {
        if (value == null) {
            throw new ValidationException(fieldLabel + " is required.");
        }
        if (value < min || value > max) {
            throw new ValidationException(fieldLabel + " must be between " + min + " and " + max + ".");
        }
        return value;
    }

    public static int parsePositiveInt(String raw, String fieldLabel) {
        try {
            int val = Integer.parseInt(raw.trim());
            if (val <= 0) {
                throw new ValidationException(fieldLabel + " must be a positive integer.");
            }
            return val;
        } catch (NumberFormatException | NullPointerException ex) {
            throw new ValidationException("Invalid " + fieldLabel + ".");
        }
    }

    public static int parseIntOrDefault(String raw, int fallback, int min, int max) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            int val = Integer.parseInt(raw.trim());
            if (val < min) return min;
            if (val > max) return max;
            return val;
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    public static LocalDate parseDateOrToday(String raw, String fieldLabel) {
        if (raw == null || raw.isBlank()) {
            return LocalDate.now();
        }
        try {
            return LocalDate.parse(raw.trim());
        } catch (DateTimeParseException ex) {
            throw new ValidationException(fieldLabel + " must be a valid date (YYYY-MM-DD).");
        }
    }
}

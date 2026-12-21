-- ============================================================================
-- Library Management System - MySQL 8.x Schema & Seed Data
-- Run this script in MySQL Workbench or MySQL CLI before starting Tomcat 10.1
-- ============================================================================

CREATE DATABASE IF NOT EXISTS library_db
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE library_db;

DROP VIEW IF EXISTS v_active_loans;
DROP TABLE IF EXISTS borrow_records;
DROP TABLE IF EXISTS members;
DROP TABLE IF EXISTS books;-- Drop in dependency order for clean re-initialization


-- ============================================================================
-- 1. Books Catalog
-- ============================================================================
CREATE TABLE books (
    book_id          INT AUTO_INCREMENT PRIMARY KEY,
    isbn             VARCHAR(20)  NOT NULL UNIQUE,
    title            VARCHAR(200) NOT NULL,
    author           VARCHAR(150) NOT NULL,
    category         VARCHAR(80)  NOT NULL,
    publisher        VARCHAR(120) DEFAULT '',
    publish_year     INT          DEFAULT NULL,
    shelf_location   VARCHAR(40)  DEFAULT '',
    total_copies     INT          NOT NULL DEFAULT 1,
    available_copies INT          NOT NULL DEFAULT 1,
    created_at       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,

    CONSTRAINT chk_books_copies CHECK (total_copies >= 0 AND available_copies >= 0 AND available_copies <= total_copies),
    INDEX idx_books_title (title),
    INDEX idx_books_author (author),
    INDEX idx_books_category (category),
    INDEX idx_books_available (available_copies)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================================
-- 2. Library Members
-- ============================================================================
CREATE TABLE members (
    member_id       INT AUTO_INCREMENT PRIMARY KEY,
    membership_code VARCHAR(20)  NOT NULL UNIQUE,
    full_name       VARCHAR(150) NOT NULL,
    email           VARCHAR(150) NOT NULL UNIQUE,
    phone           VARCHAR(25)  NOT NULL,
    member_type     ENUM('Student', 'Faculty', 'Public') NOT NULL DEFAULT 'Student',
    status          ENUM('Active', 'Suspended', 'Expired') NOT NULL DEFAULT 'Active',
    max_books       INT          NOT NULL DEFAULT 3,
    joined_date     DATE         NOT NULL,
    created_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,

    CONSTRAINT chk_members_max_books CHECK (max_books >= 1 AND max_books <= 25),
    INDEX idx_members_name (full_name),
    INDEX idx_members_status (status),
    INDEX idx_members_type (member_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================================
-- 3. Circulation / Borrow Records
-- ============================================================================
CREATE TABLE borrow_records (
    record_id   INT AUTO_INCREMENT PRIMARY KEY,
    book_id     INT NOT NULL,
    member_id   INT NOT NULL,
    issue_date  DATE NOT NULL,
    due_date    DATE NOT NULL,
    return_date DATE DEFAULT NULL,
    status      ENUM('Issued', 'Returned') NOT NULL DEFAULT 'Issued',
    fine_amount DECIMAL(8, 2) NOT NULL DEFAULT 0.00,
    notes       VARCHAR(255) DEFAULT '',
    created_at  TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_borrow_book FOREIGN KEY (book_id) REFERENCES books (book_id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_borrow_member FOREIGN KEY (member_id) REFERENCES members (member_id) ON DELETE RESTRICT ON UPDATE CASCADE,
    INDEX idx_borrow_status (status),
    INDEX idx_borrow_due (due_date),
    INDEX idx_borrow_book (book_id),
    INDEX idx_borrow_member (member_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================================
-- 4. Helpful Reporting View for Active Loans
-- ============================================================================
CREATE VIEW v_active_loans AS
SELECT
    br.record_id,
    b.book_id,
    b.isbn,
    b.title AS book_title,
    m.member_id,
    m.membership_code,
    m.full_name AS member_name,
    br.issue_date,
    br.due_date,
    GREATEST(DATEDIFF(CURDATE(), br.due_date), 0) AS overdue_days
FROM borrow_records br
JOIN books b ON b.book_id = br.book_id
JOIN members m ON m.member_id = br.member_id
WHERE br.status = 'Issued';

-- ============================================================================
-- 5. Seed Sample Data
-- ============================================================================
INSERT INTO books (isbn, title, author, category, publisher, publish_year, shelf_location, total_copies, available_copies) VALUES
('978-0134685991', 'Effective Java', 'Joshua Bloch', 'Computer Science', 'Addison-Wesley', 2018, 'CS-A1', 5, 4),
('978-0132350884', 'Clean Code', 'Robert C. Martin', 'Computer Science', 'Prentice Hall', 2008, 'CS-A2', 4, 3),
('978-0201633610', 'Design Patterns', 'Erich Gamma et al.', 'Software Engineering', 'Addison-Wesley', 1994, 'CS-B1', 3, 3),
('978-0596007126', 'Head First Design Patterns', 'Eric Freeman', 'Software Engineering', 'O''Reilly Media', 2020, 'CS-B2', 4, 4),
('978-1491950357', 'Building Microservices', 'Sam Newman', 'Architecture', 'O''Reilly Media', 2021, 'AR-C1', 3, 2),
('978-0262033848', 'Introduction to Algorithms', 'Thomas H. Cormen', 'Algorithms', 'MIT Press', 2022, 'AL-D1', 6, 6),
('978-0143127550', 'Everything Is Illuminated', 'Jonathan Safran Foer', 'Fiction', 'Penguin Books', 2003, 'FC-E1', 2, 2),
('978-0062316097', 'Sapiens: A Brief History of Humankind', 'Yuval Noah Harari', 'History', 'Harper', 2015, 'HS-F2', 4, 4),
('978-0735211292', 'Atomic Habits', 'James Clear', 'Self-Development', 'Avery', 2018, 'SD-G1', 5, 4),
('978-1449373320', 'Designing Data-Intensive Applications', 'Martin Kleppmann', 'Databases', 'O''Reilly Media', 2017, 'DB-H1', 4, 4);

INSERT INTO members (membership_code, full_name, email, phone, member_type, status, max_books, joined_date) VALUES
('LIB-1001', 'Aarav Sharma', 'aarav.sharma@university.edu', '+91-9876543210', 'Student', 'Active', 4, DATE_SUB(CURDATE(), INTERVAL 180 DAY)),
('LIB-1002', 'Priya Nair', 'priya.nair@university.edu', '+91-9823456781', 'Faculty', 'Active', 8, DATE_SUB(CURDATE(), INTERVAL 365 DAY)),
('LIB-1003', 'Rohan Verma', 'rohan.verma@example.com', '+91-9711223344', 'Public', 'Active', 3, DATE_SUB(CURDATE(), INTERVAL 90 DAY)),
('LIB-1004', 'Meera Kulkarni', 'meera.k@university.edu', '+91-9900112233', 'Student', 'Active', 4, DATE_SUB(CURDATE(), INTERVAL 45 DAY)),
('LIB-1005', 'Vikram Joshi', 'vikram.j@university.edu', '+91-9811998877', 'Student', 'Suspended', 3, DATE_SUB(CURDATE(), INTERVAL 240 DAY)),
('LIB-1006', 'Ananya Deshmukh', 'ananya.d@university.edu', '+91-9845012345', 'Faculty', 'Active', 8, DATE_SUB(CURDATE(), INTERVAL 120 DAY));

-- Sample active and returned circulation records matching available_copies above
INSERT INTO borrow_records (book_id, member_id, issue_date, due_date, return_date, status, fine_amount, notes) VALUES
(1, 1, DATE_SUB(CURDATE(), INTERVAL 5 DAY), DATE_ADD(CURDATE(), INTERVAL 9 DAY), NULL, 'Issued', 0.00, 'Semester Java reference'),
(2, 2, DATE_SUB(CURDATE(), INTERVAL 20 DAY), DATE_SUB(CURDATE(), INTERVAL 6 DAY), NULL, 'Issued', 0.00, 'Overdue sample loan'),
(5, 4, DATE_SUB(CURDATE(), INTERVAL 3 DAY), DATE_ADD(CURDATE(), INTERVAL 11 DAY), NULL, 'Issued', 0.00, 'Architecture seminar'),
(9, 3, DATE_SUB(CURDATE(), INTERVAL 7 DAY), DATE_ADD(CURDATE(), INTERVAL 7 DAY), NULL, 'Issued', 0.00, ''),
(10, 6, DATE_SUB(CURDATE(), INTERVAL 25 DAY), DATE_SUB(CURDATE(), INTERVAL 11 DAY), DATE_SUB(CURDATE(), INTERVAL 12 DAY), 'Returned', 0.00, 'Returned on time');

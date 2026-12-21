# Library Management System (Java + MySQL + Tomcat 10.1)

A full-stack **Library Management System** built without Spring Boot using **Jakarta EE 10 Servlets**, **JDBC**, **MySQL 8**, and a responsive **HTML5 / CSS3 / Vanilla ES6 JavaScript** frontend.

## Key Features
- **Books CRUD**: Create, search (by title, author, ISBN, publisher, shelf), filter by category/availability, sort columns, paginate, edit with active-loan copy validation, single & bulk delete, and CSV export.
- **Members CRUD**: Register students, faculty, and public members with auto-generated `LIB-XXXX` codes, live loan quota tracking, status management (`Active`, `Suspended`, `Expired`), search, filter, sort, and CSV export.
- **Issue & Return Circulation**: ACID MySQL transactions (`SELECT ... FOR UPDATE`) to prevent over-issuing copies or exceeding member quotas, plus automatic overdue day and fine calculation on return.
- **Dashboard & Health Check**: Real-time KPI summary, clickable category distribution bars, recent circulation feed, light/dark theme toggle, and a live JDBC `/api/health` indicator.

## Project Structure
```text
LibraryManagementSystem/
├── sql/library_db.sql                          # MySQL schema, view, indexes & seed data
├── pom.xml                                     # Optional Maven WAR configuration
├── src/main/
│   ├── java/com/library/
│   │   ├── config/DBConfig.java                # JDBC & app settings loader
│   │   ├── dao/                                # BookDAO, MemberDAO, BorrowDAO, DashboardDAO
│   │   ├── model/                              # Book, Member, BorrowRecord
│   │   ├── servlet/                            # Jakarta 6 Servlets (/api/books, /api/members, /api/borrows, ...)
│   │   └── util/                               # Zero-dependency JsonUtil & ValidationUtil
│   ├── resources/db.properties                 # MySQL connection credentials
│   └── webapp/
│       ├── index.html                          # Responsive single-page interface
│       ├── css/styles.css                      # Light/dark CSS3 design system
│       ├── js/{api.js,ui.js,app.js}            # Modular ES6 client
│       └── WEB-INF/
│           ├── web.xml                         # Jakarta EE 6.0 deployment descriptor
│           └── lib/                            # Place mysql-connector-j-*.jar here (for Dynamic Web Project)
```

## Setup & Run in Eclipse with Tomcat v10.1

### 1. Initialize MySQL Database
1. Open **MySQL Workbench** or **MySQL CLI** and execute `sql/library_db.sql`.
2. Edit `src/main/resources/db.properties` and set your `db.username` and `db.password` (defaults to `root` / `root`).

### 2. Import into Eclipse IDE
You can run this either as a **Dynamic Web Project** (no Maven required) or as a **Maven Project**:

#### Option A: Eclipse Dynamic Web Project (Recommended)
1. Download **`mysql-connector-j-8.x.x.jar`** (from MySQL Connector/J) and copy it into `src/main/webapp/WEB-INF/lib/`.
2. In Eclipse: **File → Import → General → Existing Projects into Workspace** → select the `LibraryManagementSystem` folder.
3. Verify Tomcat v10.1 runtime: Right-click project → **Properties → Targeted Runtimes** → ensure your **Apache Tomcat v10.1** server is checked (if your runtime has a different name, select it here and click Apply and Close).
4. Right-click project → **Run As → Run on Server** → choose **Tomcat v10.1 Server at localhost**.
5. Open: `http://localhost:8080/LibraryManagementSystem/`

#### Option B: Eclipse Maven Project
1. In Eclipse: **File → Import → Maven → Existing Maven Projects** → select `LibraryManagementSystem`.
2. Right-click project → **Maven → Update Project** (downloads `mysql-connector-j` automatically).
3. Right-click project → **Run As → Run on Server** → choose **Apache Tomcat v10.1**.

## REST API Endpoints
| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/api/health` | Verify MySQL JDBC connectivity |
| `GET` | `/api/dashboard` | KPI stats, categories, recent loans |
| `GET` | `/api/books` | List/search/filter/sort/paginate books |
| `POST` | `/api/books` | Create a new book |
| `PUT` | `/api/books/{id}` | Update book details & copy counts |
| `DELETE` | `/api/books/{id}` | Delete a book |
| `POST` | `/api/books/bulk-delete` | Bulk-delete selected books (`{"ids": [...]}`) |
| `GET` | `/api/members` | List/search/filter/sort/paginate members |
| `POST` | `/api/members` | Register a new member |
| `PUT` | `/api/members/{id}` | Update member details/status |
| `DELETE` | `/api/members/{id}` | Delete a member |
| `GET` | `/api/borrows` | List/filter/search borrow records |
| `POST` | `/api/borrows/issue` | Issue a book (transactional) |
| `PUT` | `/api/borrows/{id}/return` | Return a book & compute overdue fine |

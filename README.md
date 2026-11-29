# COVID Vaccination Management System

A full-stack web application where users book COVID vaccine appointments in the
correct order and download PDF certificates, and administrators monitor the
vaccination status of every user.

## Features

**User portal**
- Register, log in, and reset a forgotten password by email
- View personal details and vaccination status
- Book Vaccine A, then Vaccine B (B unlocks only after A is completed)
- Download a PDF certificate for each completed vaccine

**Admin portal (separate login)**
- Dashboard counters: total, fully, partially and not vaccinated
- Search users by name or email and filter by status
- Mark booked appointments as completed

## Business rules
1. Vaccine A can be booked if it is not already booked or completed.
2. Vaccine B can be booked only after A is **completed**.
3. Appointment dates cannot be in the past.
4. Only an admin can mark an appointment completed.
5. A certificate is available only for a completed vaccine.
6. Overall status is derived: none done = Not vaccinated, A only = Partially, A and B = Fully.

| User state | Vaccine A | Vaccine B | Overall |
|---|---|---|---|
| Both done | Completed | Completed | Fully vaccinated |
| One done | Completed | Pending (can book) | Partially vaccinated |
| None done | Pending (can book) | Locked | Not vaccinated |

## Tech stack
| Layer | Technology |
|---|---|
| Backend | Java 21, Spring Boot 4, Spring Data JPA, Spring Security |
| Auth | JWT (jjwt), BCrypt, role-based access (USER / ADMIN) |
| Database | MySQL 8.4 (Docker) |
| PDF | OpenPDF |
| Email (dev) | Spring Mail with Mailpit (Docker) |
| Frontend | HTML, CSS, JavaScript (fetch API), served by Spring Boot |
| Tests | JUnit 5, Mockito, AssertJ |

## Architecture
```
Browser (HTML/JS) --JSON--> Controller --> Service (business rules) --> Repository --> MySQL
```
Controllers only translate HTTP. All rules live in the service layer.
Vaccination status is **calculated** from appointment records and never stored,
so there is a single source of truth.

## Database
```mermaid
erDiagram
    USERS ||--o{ APPOINTMENTS : has
    USERS ||--o{ PASSWORD_RESET_TOKENS : requests
    USERS {
        bigint id PK
        string name
        string email UK
        string password "BCrypt hash"
        string phone
        int age
        string role "USER or ADMIN"
    }
    APPOINTMENTS {
        bigint id PK
        bigint user_id FK
        string vaccine_type "A or B"
        date appointment_date
        string status "BOOKED, COMPLETED, CANCELLED"
        date completed_date
        string certificate_number
    }
    PASSWORD_RESET_TOKENS {
        bigint id PK
        bigint user_id FK
        string token_hash "SHA-256"
        datetime expires_at
    }
```

## Running locally
Prerequisites: JDK 21 (17+), Docker Desktop, Maven (or the included wrapper).

```bash
git clone https://github.com/YOUR-USERNAME/covid-vaccination-system.git
cd covid-vaccination-system
docker compose up -d          # MySQL (port 3307) and Mailpit
./mvnw spring-boot:run        # Windows: mvnw.cmd spring-boot:run
```

| What | URL |
|---|---|
| Application | http://localhost:1010 |
| Caught emails (Mailpit) | http://localhost:8025 |

### Demo accounts (dev profile only)
| Role | Email | Password | State |
|---|---|---|---|
| User | ravi@mail.com | password123 | Fully vaccinated |
| User | sita@mail.com | password123 | A done, B pending |
| User | arun@mail.com | password123 | Nothing done |
| Admin | admin@vaccine.com | Admin@123 | |

Reset all data: `docker compose down -v && docker compose up -d`, then restart the app.

### Configuration (environment variables)
| Variable | Purpose | Default (dev only) |
|---|---|---|
| `DB_PASSWORD` | MySQL password | `vaccine_pass` |
| `JWT_SECRET` | JWT signing key (32+ chars) | dev placeholder |
| `ADMIN_PASSWORD` | Seeded admin password | `Admin@123` |

Always set these in any real deployment. Demo users are created only under the `dev` profile.

## API
| Method | Endpoint | Access | Purpose |
|---|---|---|---|
| POST | `/api/auth/register` | Public | Register a user |
| POST | `/api/auth/user/login` | Public | User login (rejects admins) |
| POST | `/api/auth/admin/login` | Public | Admin login (rejects users) |
| POST | `/api/auth/user/forgot-password` | Public | Email a reset link |
| POST | `/api/auth/admin/forgot-password` | Public | Email a reset link (admins) |
| POST | `/api/auth/reset-password` | Public | Set a new password with the token |
| GET | `/api/user/me` | USER | Own details |
| GET | `/api/user/status` | USER | Status of Vaccine A and B |
| GET | `/api/user/appointments` | USER | Own appointments |
| POST | `/api/user/book?type=A&date=2026-12-05` | USER | Book an appointment |
| GET | `/api/user/certificate/{A|B}` | USER | Download the PDF |
| GET | `/api/admin/users?search=&status=` | ADMIN | List users with status |
| GET | `/api/admin/summary` | ADMIN | Dashboard counters |
| PUT | `/api/admin/appointments/{id}/complete` | ADMIN | Mark completed |

A Postman collection is in `docs/`.

## Security
- Passwords hashed with BCrypt; public registration always creates a USER
- Stateless JWT authentication; the user ID comes from the signed token, never from the request
- Separate login endpoints per role, with identical generic error messages
- Password reset: 256-bit random token, only its SHA-256 hash stored, 30-minute expiry, single use,
  the same response for known and unknown emails, email sent asynchronously
- Role-based URL rules (`/api/admin/**` for ADMIN, `/api/user/**` for USER), 401 and 403 as JSON
- Frontend renders data with `textContent` (no `innerHTML`) to prevent XSS
- Input validation with Bean Validation; unexpected errors are logged and returned as a generic message

## Testing
- N unit tests (JUnit 5 and Mockito): booking rules, status for all three user types,
  role separation on login, JWT forgery and expiry, password reset
- Manual break-it log: [docs/TEST-LOG.md](docs/TEST-LOG.md)

## Screenshots
| User dashboard | Admin dashboard |
|---|---|
| ![user](docs/screenshots/user-dashboard-sita.png) | ![admin](docs/screenshots/admin-dashboard.png) |

## Known limitations and future work
- Booking race condition on simultaneous requests (fix: database constraint or locking)
- Admin list is not paginated and calculates status per user (fix: pagination and bulk queries)
- JWT in `localStorage` (production: httpOnly cookies), no refresh tokens
- Existing tokens stay valid after a password reset
- No rate limiting on login or reset requests
- Ideas: hospitals and time slots, QR code on certificates, booster dose, Swagger UI,
  Docker image for the app, Testcontainers integration tests, React frontend

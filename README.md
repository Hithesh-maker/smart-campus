# Smart Campus Event Management System

University event management, registration, QR admission pass, PDF ticket/certificate, attendance analytics, and feedback platform built with **Java 23**, **Spring Boot 4.1.1**, **Thymeleaf**, **Spring Security**, **Spring Data JPA**, **Flyway**, **MySQL 8**, **OpenPDF**, and **ZXing**.

---

## 1. Framework & Architecture Decision

- **Existing & Retained Framework:** Java 23 + Spring Boot 4.1.1 (`spring-boot-starter-webmvc`, `spring-boot-starter-thymeleaf`, `spring-boot-starter-data-jpa`, `spring-boot-starter-security`, `spring-boot-starter-actuator`, `spring-boot-starter-flyway`, `flyway-mysql`, `spring-boot-starter-mail`, `mysql-connector-j`, `openpdf:2.0.3`, `zxing:3.5.3`).
- **Git History Verification:** Commit history (`077ae92` → `e35fca5`, tagged `phase1-audit-baseline`) shows `smart-campus` has always been implemented in Java + Spring Boot; no prior Python version of `smart-campus` existed. Retaining and hardening Spring Boot avoids an unnecessary rewrite while preserving all features and database records.
- **Security Architecture:** Stateful Spring Security sessions (`JSESSIONID`) with `BCryptPasswordEncoder`, `@EnableMethodSecurity`, DB-backed fail-closed department authorization (`CampusSecurityService`), strict ownership checks on tickets/badges/certificates/bookings/cancellations, CSRF enforcement across browser forms and `/api/**` AJAX calls, and per-IP `RateLimitingFilter` protection on `/login`, `/register`, `/api/feedback`, and `/api/events/*/questions`.

---

## 2. Prerequisites

- **JDK:** Java 23
- **Database:** MySQL 8.0+ (for `dev` / `prod`; tests run isolated in H2 `MODE=MySQL` with Flyway + `ddl-auto=validate`)
- **Optional Container Runtime:** Docker & Docker Compose
- **Build Tool:** Included Maven Wrapper (`./mvnw` / `mvnw.cmd`)

---

## 3. Environment Configuration & Profiles

1. Copy `.env.example` to `.env` (gitignored):
   ```powershell
   copy .env.example .env
   ```
2. Set `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, and `APP_BASE_URL` in `.env`.
3. **Profiles:**
   - `dev` (`application-dev.properties`): `ddl-auto=validate` (with Flyway `baseline-on-migrate=true`), Thymeleaf cache off; optional `SEED_ENABLED=true` with env-supplied seed passwords when `users` is empty.
   - `prod` (`application-prod.properties`): `ddl-auto=validate`, seeding disabled, `HttpOnly` + `Secure` + `SameSite=Lax` cookies, stack traces hidden.
   - `test` (`src/test/resources/application.properties`): In-memory H2 (`MODE=MySQL`) with Flyway + `ddl-auto=validate` so live MySQL data is never modified during test runs.

---

## 4. Database Setup & Flyway Migrations

- Flyway baseline migration lives at [src/main/resources/db/migration/V1__init_schema.sql](src/main/resources/db/migration/V1__init_schema.sql) and reference DDL is at [smart_campus_schema_reference.sql](smart_campus_schema_reference.sql).
- `spring.flyway.baseline-on-migrate=true` (`baseline-version=1`) allows Flyway to initialize fresh databases automatically while preserving existing populated MySQL databases without destructive resets.

---

## 5. Build, Test, Run & Docker

- **Set `JAVA_HOME`** (Windows PowerShell if not globally set):
  ```powershell
  $env:JAVA_HOME="C:\Program Files\Java\jdk-23"
  ```
- **Run full automated test suite, Flyway validation, live Tomcat HTTP tests, package JAR & JaCoCo report:**
  ```powershell
  .\mvnw.cmd clean package
  ```
  JaCoCo coverage report outputs to `target/site/jacoco/`.
- **Run locally (`dev` profile with `.env`):**
  ```powershell
  .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"
  ```
- **Run with Docker Compose:**
  ```powershell
  docker compose up --build
  ```

---

## 6. Key Endpoints Summary

| Route | Access | Purpose |
|---|---|---|
| `GET /`, `GET /events`, `GET /events/{id}` | Public | Event catalog & details |
| `GET /actuator/health`, `GET /actuator/info` | Public (`metrics` & other endpoints `SUPER_ADMIN`) | Liveness/readiness probes |
| `POST /register` | Public (rate-limited) | Student self-registration (locked to `ROLE_STUDENT`) |
| `GET/POST /events/*/register*`, `POST /events/waitlist` | Authenticated | Individual, team (2–4), and waitlist registration |
| `GET /my-registrations`, `POST /my-registrations/cancel/{id}` | Authenticated owner / dept staff / admin | Bookings & cancellation |
| `GET /registrations/{id}/pdf\|badge\|certificate` | Authenticated owner / dept staff / admin | PDF ticket, badge, E-certificate |
| `GET /verify/certificate/{code}`, `GET /api/public/certificates/verify/{code}` | Public | Public certificate verification |
| `GET/POST /api/events/{id}/questions*` | Public read/ask/upvote (CSRF + rate-limited); staff toggle | Live Q&A |
| `POST/PUT /api/events*`, `/api/registrations*`, `/api/admin/checkin` | Admin or DB-dept-scoped Coordinator | Event, registration & QR check-in APIs |
| `GET/POST /admin/users*`, `/admin/analytics`, `/admin/notifications`, `/api/admin/certificates/revoke` | `ROLE_SUPER_ADMIN` | Staff provisioning, analytics, outbox, cert revocation |

---

## 7. Security Notes & Known Limitations

- **Credential Rotation:** Prior Git commits (`phase1-audit-baseline` / `e35fca5`) contained local MySQL credentials and demo seed passwords (`application.properties`, `Run.txt`, `DataInitializer.java`, `login.html`, `scratch/*.py`). Rotate your MySQL password and seeded account passwords before staging/production use.
- **Payment Gateway Scope:** Paid event fees are calculated server-side cleanly without trusting client inputs, generating campus transaction references (`PAY-TXN-...` / `PAY-TEAM-...`) ready to plug into an external gateway webhook (Razorpay/Stripe) when merchant credentials are configured.
- **Optional SMTP Dispatch:** Setting `MAIL_ENABLED=true` alongside standard `spring.mail.*` environment variables enables live SMTP HTML dispatch via `JavaMailSender` in addition to the database `notification_logs` outbox.

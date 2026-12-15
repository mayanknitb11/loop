# Slot Booking System (Clinic / Hospital) — Design Document

## 1. Overview
This document describes a simple local-first Slot Booking system for clinics/hospitals. The system supports multiple clinics and clinic-specific slots. A user logs in with just a username, selects a clinic, views slots, books a slot, and can view/cancel their bookings.

The deliverable is a project with **separate frontend and backend codebases**, runnable entirely on `localhost`.

**Scope simplification:** no password/JWT auth. Clinic/slot data is pre-ingested via backend APIs/seed.

---

## 2. Goals
- Let a user enter the platform with just a username (no password).
- Allow users to discover clinics and view available slots.
- Allow users to hold a slot, complete mock payment, and confirm/cancel bookings safely (no double booking).
- Allow users to see their current and past bookings.
- Run locally with MySQL + Redis + backend API + frontend web app.

> **Simplification note:** User authentication/authorization is out of scope. Clinics, slot configs, and slots are pre-ingested via backend APIs/seed scripts. The UI focuses on the user flow: login by username -> choose clinic -> choose slot -> payment (mock success/fail) -> booking result.

---

## 3. Functional Requirements (FR)

### 3.1 User (Simple Login)
- **FR-1**: User can "log in" by entering a `userName` only (no password, no signup flow).
- **FR-2**: If the username exists, the system uses that user; if not, the system creates a basic user record (pre-ingested users are also supported).
- **FR-3**: Logged-in user context is maintained on frontend (e.g., localStorage) and sent to backend via a simple header like `X-User-Name` or `userId`.
- **FR-4**: User can switch to a different username (simple logout/switch user).

### 3.2 Clinic & Slot Data (Pre-ingested)
- **FR-5**: Clinics are pre-ingested in the system (via backend API/seed). Each clinic has basic details (name, address, city, contact).
- **FR-6**: Each clinic has slot configuration provided at onboarding time (working days/hours, slot duration). Config is pre-ingested and can be changed later via backend API (no admin UI required).
- **FR-7**: Slots are pre-generated (or generated via backend API) from clinic slot config.

### 3.3 Slot Discovery & Availability
- **FR-8**: User can view a list of clinics.
- **FR-9**: User can select a clinic and view available slots by date.
- **FR-10**: System shows slot status (`OPEN`, `BOOKED`).

### 3.4 Booking Flow
- **FR-11**: Logged-in user selects an `OPEN` slot and initiates booking.
- **FR-12**: On initiate, system acquires a **Redis TTL lock** for the slot and marks slot as `HELD` (so no other user can reach payment page for same slot). A booking is created with status `PENDING_PAYMENT`.
- **FR-13**: User is taken to a **mock payment page** with Success/Fail actions.
- **FR-14**: On payment **SUCCESS**: booking becomes `CONFIRMED`, slot becomes `BOOKED`, lock is released.
- **FR-15**: On payment **FAIL**: booking becomes `FAILED`, slot becomes `OPEN`, lock is released.
- **FR-16**: If user takes no action and Redis TTL expires, hold is released automatically (slot becomes available again; stale pending booking is marked `FAILED` on cleanup).
- **FR-17**: User can view their bookings, separated as **current/upcoming** and **past** bookings.
- **FR-18**: User can cancel their own `CONFIRMED` booking (booking `CANCELLED`, slot `OPEN`).
- **FR-19**: System prevents booking a past slot and prevents concurrent double booking.

---

## 4. Booking & Slot Lifecycle (States)

### 4.1 Slot States
1. **OPEN** — available for booking.
2. **HELD** — temporarily locked for a user who is on payment page.
3. **BOOKED** — payment successful, slot confirmed.

### 4.2 Booking States
1. **PENDING_PAYMENT** — user initiated booking and slot is held; awaiting mock payment.
2. **CONFIRMED** — payment success; slot booked.
3. **FAILED** — payment failed or hold expired.
4. **CANCELLED** — user cancelled a confirmed booking.

**Flow:**
- `OPEN` -> user clicks book/initiate -> Redis TTL lock acquired + slot `HELD` + booking `PENDING_PAYMENT` -> user goes to payment page.
- Payment **SUCCESS** -> booking `CONFIRMED`, slot `BOOKED`, lock released.
- Payment **FAIL** -> booking `FAILED`, slot `OPEN`, lock released.
- No action / TTL expires -> Redis lock expires; slot is released back to `OPEN` on cleanup, booking marked `FAILED`.
- User cancels confirmed booking -> booking `CANCELLED`, slot `OPEN`.

---

## 5. Non-Functional Requirements (NFR)
- **NFR-1 (Consistency)**: No two users can successfully book the same clinic slot at the same time.
- **NFR-2 (Concurrency)**: Handle concurrent booking attempts using Redis distributed lock + DB unique/transactional checks.
- **NFR-3 (Performance)**: Slot listing API responds within 500 ms for a 7-day range on local/dev-sized data.
- **NFR-4 (Local-first)**: Fully runnable on localhost without external cloud dependencies.
- **NFR-5 (Simplicity)**: Minimal setup; no password/JWT auth flow (username-only login for demo).
- **NFR-6 (Reliability)**: Booking operation is safe under retries/concurrent clicks (DB transaction + constraints).
- **NFR-7 (Observability)**: Basic logs for booking attempts, lock acquisition, conflicts, cancellations.
- **NFR-8 (Maintainability)**: Separate frontend/backend codebases, clear module boundaries, migration-based DB schema.
- **NFR-9 (Data Integrity)**: Foreign keys, unique constraints, and transactional updates for slot+booking state changes.

---

## 6. Out of Scope
- User authentication/authorization (passwords, JWT, roles/permissions, signup/forgot password).
- Admin UI for clinic onboarding/slot configuration (data is pre-ingested via backend APIs/seed).
- Online payments/refunds.
- Real-time video consultation.
- Doctor-specific multi-resource scheduling (clinic-level slots only).
- Notifications (SMS/WhatsApp/email reminders).
- Calendar sync, analytics dashboards, mobile native apps.
- Distributed deployment/Kubernetes setup (local docker-compose is sufficient).

---

## 7. Proposed Tech Stack (Localhost-Compatible)

### 7.1 Backend (separate codebase: `backend/`)
- **Language/Framework**: Java 17+ + Spring Boot
- **Build**: Maven
- **DB**: MySQL 8.x (Spring Data JPA + Hibernate)
- **Migrations**: Flyway (or SQL init scripts)
- **Cache/Locking**: Redis 7.x (Spring Data Redis / Lettuce)
- **Validation**: Jakarta Bean Validation (`spring-boot-starter-validation`)
- **API Docs**: `springdoc-openapi` (Swagger UI at `/swagger-ui.html`)
- **Boilerplate (optional)**: Lombok

### 7.2 Frontend (separate codebase: `frontend/`)
- **Stack**: Plain HTML + CSS + JavaScript (no build step, minimal)
- **API layer**: single `api.js` with configurable `BASE_URL`
- **Goal**: simple module to call backend APIs only (easy to debug)

### 7.3 Local Infrastructure
- Docker Compose for MySQL + Redis
- Backend: `http://localhost:8080`
- Frontend: `http://localhost:5500` (or just open `index.html` / simple static server)
- MySQL: `localhost:3306`
- Redis: `localhost:6379`

---

## 8. High-Level Architecture

### 8.1 Components
- **Frontend (simple static module)**: user flow (username login -> clinic list -> slots -> booking -> my bookings). Calls backend APIs only.
- **Backend API (Spring Boot)**: business logic and booking orchestration.
- **MySQL**: source of truth for users, clinics, slot configs, slots, bookings.
- **Redis**: distributed lock for slot booking critical section.

### 8.2 Backend Architecture (follows `.cursor/rules/backend-architecture.mdc`)
- **Java + Spring Boot**, single Maven project (no multi-module unless needed).
- **Simple layered package structure** (by layer, not domain-modular tree):
  - `controller/` — HTTP only (request/response mapping, `@Valid`)
  - `service/` — business logic (interfaces + implementations)
  - `repository/` — data access (Spring Data JPA)
  - `model/` — JPA entities/enums
  - `dto/` — request/response DTO records
  - `config/` — Redis, CORS, Swagger/OpenAPI config
  - `exception/` — `BusinessException` + `GlobalExceptionHandler`
- **SOLID principles**:
  - **S**: controller = HTTP, service = business rules, repository = DB, redis lock utility = locking only.
  - **O**: extend via interfaces/new implementations (e.g., lock provider) without modifying working code.
  - **L**: implementations honor interface contracts.
  - **I**: small focused interfaces (`BookingService`, `SlotService`, `SlotLockService`).
  - **D**: depend on abstractions; use **constructor injection** only (no field `@Autowired`).
- **Swagger/OpenAPI**: `springdoc-openapi`, annotate with `@Tag`, `@Operation`, `@ApiResponse`; Swagger UI at `/swagger-ui.html`.

### 8.3 Frontend Architecture (follows `.cursor/rules/frontend-simplicity.mdc`)
- Minimal plain HTML/CSS/JS (no build step, no framework unless truly needed).
- All backend calls in one `api.js` with configurable `BASE_URL`.
- Readable code, visible errors in UI, `console.log` for key request/response flows.
- No state-management libraries, no deep component trees.

### 8.4 Hold + Payment + Concurrency Control (Key Decision)
To ensure no two users can reach payment for the same slot:

1. **Initiate** (`POST /api/v1/bookings/initiate`):
   - Acquire Redis lock `lock:slot:{slotId}` with `SET key token NX PX <hold-ttl-ms>` (TTL config-driven from `application.yml`).
   - In DB transaction (`FOR UPDATE` on slot): validate slot is `OPEN`, mark slot `HELD`, create booking `PENDING_PAYMENT` with `holdToken` + `holdExpiresAt`.
   - **Do not release lock** yet (lock TTL is the hold window).
2. **Payment** (`POST /api/v1/bookings/{id}/payment`):
   - Validate booking is `PENDING_PAYMENT` and belongs to user.
   - If Redis lock is missing -> hold expired -> return error and cleanup stale hold.
   - In DB transaction: `SUCCESS` => booking `CONFIRMED`, slot `BOOKED`; `FAIL` => booking `FAILED`, slot `OPEN`.
   - Release Redis lock (token-checked Lua script).
3. **TTL expiry (no user action)**:
   - Redis key expires automatically.
   - Slot/booking are cleaned up lazily on next slot list/initiate (and can also be scheduled).

This gives double protection:
- Redis TTL lock blocks concurrent users from entering payment.
- DB transaction + row lock prevents inconsistent state transitions.

---

## 9. Database Schema (MySQL)

> Naming convention: snake_case tables/columns. All timestamps in UTC (`TIMESTAMP`). Use InnoDB.

### 9.1 Tables

#### `users`
(Pre-ingested or auto-created on username login)
| Column | Type | Constraints | Notes |
|---|---|---|---|
| id | BIGINT PK AUTO_INCREMENT | PK | |
| user_name | VARCHAR(50) | NOT NULL, UNIQUE | login identifier (no password) |
| name | VARCHAR(100) | NULL | display name (optional) |
| phone | VARCHAR(20) | NULL | optional |
| created_at | TIMESTAMP | NOT NULL DEFAULT CURRENT_TIMESTAMP | |

#### `clinics`
(Pre-ingested)
| Column | Type | Constraints | Notes |
|---|---|---|---|
| id | BIGINT PK AUTO_INCREMENT | PK | |
| name | VARCHAR(150) | NOT NULL | |
| address_line1 | VARCHAR(255) | NOT NULL | |
| city | VARCHAR(100) | NOT NULL | |
| state | VARCHAR(100) | NULL | |
| phone | VARCHAR(20) | NULL | |
| is_active | BOOLEAN | NOT NULL DEFAULT TRUE | |
| created_at | TIMESTAMP | NOT NULL DEFAULT CURRENT_TIMESTAMP | |

Indexes: `INDEX (city)`, `INDEX (name)`

#### `clinic_slot_configs`
Stores slot schedule per clinic (provided at onboarding, can be changed later via backend API).
| Column | Type | Constraints | Notes |
|---|---|---|---|
| id | BIGINT PK AUTO_INCREMENT | PK | |
| clinic_id | BIGINT | NOT NULL, FK -> clinics.id | |
| day_of_week | TINYINT | NOT NULL | 0=Sun..6=Sat |
| open_time | TIME | NOT NULL | |
| close_time | TIME | NOT NULL | |
| slot_duration_minutes | SMALLINT | NOT NULL | e.g. 15/30 |
| is_active | BOOLEAN | NOT NULL DEFAULT TRUE | |
| created_at | TIMESTAMP | NOT NULL DEFAULT CURRENT_TIMESTAMP | |
| updated_at | TIMESTAMP | NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP | |

Indexes: `INDEX (clinic_id, day_of_week, is_active)`

#### `slots`
Pre-generated slot instances (from config) that users can book.
| Column | Type | Constraints | Notes |
|---|---|---|---|
| id | BIGINT PK AUTO_INCREMENT | PK | |
| clinic_id | BIGINT | NOT NULL, FK -> clinics.id | |
| slot_date | DATE | NOT NULL | |
| start_time | TIME | NOT NULL | |
| end_time | TIME | NOT NULL | |
| status | ENUM('OPEN','BOOKED') | NOT NULL DEFAULT 'OPEN' | availability |
| created_at | TIMESTAMP | NOT NULL DEFAULT CURRENT_TIMESTAMP | |
| updated_at | TIMESTAMP | NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP | |

Constraints/Indexes:
- `UNIQUE (clinic_id, slot_date, start_time)` (prevents duplicate slots)
- `INDEX (clinic_id, slot_date, status)`

#### `bookings`
Booking records (source of truth for slot bookings).
| Column | Type | Constraints | Notes |
|---|---|---|---|
| id | BIGINT PK AUTO_INCREMENT | PK | |
| booking_ref | VARCHAR(32) | NOT NULL, UNIQUE | public ref (e.g. BK001) |
| clinic_id | BIGINT | NOT NULL, FK -> clinics.id | |
| slot_id | BIGINT | NOT NULL, FK -> slots.id | |
| user_id | BIGINT | NOT NULL, FK -> users.id | booked by |
| status | ENUM('CONFIRMED','CANCELLED') | NOT NULL | booking status |
| cancelled_at | TIMESTAMP | NULL | set on cancel |
| created_at | TIMESTAMP | NOT NULL DEFAULT CURRENT_TIMESTAMP | |
| updated_at | TIMESTAMP | NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP | |

Constraints/Indexes:
- `INDEX (user_id, created_at)` (for "my bookings")
- `INDEX (clinic_id, slot_id)`
- `INDEX (slot_id, status)`
- **Active-booking protection** (recommended): add generated column `active_slot_flag` as `CASE WHEN status='CONFIRMED' THEN 1 ELSE NULL END` and `UNIQUE (slot_id, active_slot_flag)`. This ensures only one active CONFIRMED booking per slot at DB level.

### 9.2 Entity Relationships
- `clinics (1) -> (many) clinic_slot_configs`
- `clinics (1) -> (many) slots`
- `users (1) -> (many) bookings`
- `slots (1) -> (many) bookings` (but only one active `CONFIRMED` booking at a time)

### 9.3 Slot Generation Strategy (Simple)
- Slots are pre-generated from `clinic_slot_configs` using a backend setup API/seed script.
- Generation is idempotent (uses unique slot key) so running it again does not create duplicates.
- If config changes later, regenerate future OPEN slots via backend API (existing BOOKED slots are not changed).

---

## 10. API Design (REST)

Base URL: `http://localhost:8080/api/v1`  
No auth/JWT. User is identified by `userName`/`userId` passed in request.

**Uniform API contract (per backend rules):** all endpoints return DTOs wrapped in `ApiResponse<T>` (no JPA entities at boundary). Errors are thrown as `BusinessException` and mapped by one global `@RestControllerAdvice`.

```java
public record ApiResponse<T>(boolean success, T data, String error, Instant timestamp) {
    public static <T> ApiResponse<T> ok(T data)      { return new ApiResponse<>(true, data, null, Instant.now()); }
    public static <T> ApiResponse<T> error(String m) { return new ApiResponse<>(false, null, m, Instant.now()); }
}
```

Success example:
```json
{ "success": true, "data": { ... }, "error": null, "timestamp": "2026-04-10T10:00:00Z" }
```
Error example:
```json
{ "success": false, "data": null, "error": "Slot is already booked", "timestamp": "2026-04-10T10:00:00Z" }
```

### 10.1 User (simple login)
#### `POST /users/login`
- Body: `{ "userName": "mayank" }`
- Behavior: finds existing user by `userName`; creates one if not found.
- 200:
```json
{ "success": true, "data": { "id": 1, "userName": "mayank" } }
```

### 10.2 Clinics (pre-ingested, read APIs for UI)
#### `GET /clinics`
- 200: list of clinics

#### `GET /clinics/:clinicId`
- 200: clinic details

#### `POST /clinics` (pre-ingest/seed API)
- Body: `{ "name", "addressLine1", "city", "state", "phone" }`
- 201: created clinic

### 10.3 Slot Config & Slots (pre-ingested/setup APIs)
#### `POST /clinics/:clinicId/slot-config` (pre-ingest/setup)
- Body:
```json
{
  "schedule": [
    { "dayOfWeek": 1, "openTime": "09:00", "closeTime": "13:00", "slotDurationMinutes": 30 }
  ]
}
```
- 201: config saved

#### `POST /clinics/:clinicId/slots/generate` (setup)
- Body: `{ "from": "2026-04-10", "to": "2026-04-17" }`
- 200: generates slot rows from config (idempotent)

#### `GET /clinics/:clinicId/slots`
- Query: `date=YYYY-MM-DD`
- 200:
```json
{
  "success": true,
  "data": [
    { "id": 101, "clinicId": 1, "slotDate": "2026-04-10", "startTime": "09:00", "endTime": "09:30", "status": "OPEN" },
    { "id": 102, "clinicId": 1, "slotDate": "2026-04-10", "startTime": "09:30", "endTime": "10:00", "status": "BOOKED" }
  ]
}
```

### 10.4 Bookings (user flow)
#### `POST /bookings/initiate`
- Body: `{ "userId": 1, "clinicId": 1, "slotId": 101 }`
- Behavior: acquires Redis TTL hold lock, sets slot `HELD`, creates booking `PENDING_PAYMENT`.
- 200:
```json
{
  "success": true,
  "data": {
    "id": 5001,
    "bookingRef": "BK0001",
    "status": "PENDING_PAYMENT",
    "slotId": 101,
    "holdExpiresAt": "2026-04-10T10:02:00Z"
  }
}
```
- Errors: `409` (slot held/booked), `404` not found.

#### `POST /bookings/{bookingId}/payment` (mock)
- Body: `{ "userId": 1, "paymentStatus": "SUCCESS" }` or `"FAIL"`
- `SUCCESS`: booking `CONFIRMED`, slot `BOOKED`, lock released.
- `FAIL`: booking `FAILED`, slot `OPEN`, lock released.
- If hold expired: `400 Booking hold expired...`

#### `GET /bookings/my`
- Query: `userId=1`
- 200: returns user's bookings split into `current` and `past` (includes FAILED/CANCELLED in past).

#### `POST /bookings/:bookingId/cancel`
- Body: `{ "userId": 1 }`
- 200: confirmed booking marked `CANCELLED`, slot moved back to `OPEN`.

### 10.5 Health
#### `GET /health`
- 200: `{ "status": "ok", "db": "up", "redis": "up" }`

---

## 11. Core Booking Flow (Detailed)

### 11.1 Book Slot (Happy Path)
1. User logs in with username (`POST /users/login`) and frontend stores user.
2. Frontend calls `GET /clinics` and user selects a clinic.
3. Frontend calls `GET /clinics/:id/slots?date=...` and shows OPEN slots.
4. User clicks "Book" -> frontend calls `POST /bookings` with `userId`, `clinicId`, `slotId`.
5. Backend acquires Redis lock `lock:slot:{slotId}` (`SET NX PX 10000`).
6. Backend starts MySQL transaction:
   - `SELECT * FROM slots WHERE id=? FOR UPDATE`
   - ensure slot is `OPEN` (and not in past)
   - ensure no active `CONFIRMED` booking exists for slot
   - `INSERT INTO bookings (... status='CONFIRMED' ...)`
   - `UPDATE slots SET status='BOOKED' WHERE id=? AND status='OPEN'`
7. Commit transaction.
8. Release Redis lock (token-checked).
9. Return booking confirmation.

### 11.2 Cancel Booking
1. User clicks Cancel on "My Bookings" -> frontend calls `POST /bookings/:id/cancel`.
2. Backend verifies booking belongs to the user.
3. DB transaction:
   - lock booking row `FOR UPDATE`
   - ensure status is `CONFIRMED`
   - update booking to `CANCELLED`, set `cancelled_at`
   - update slot to `OPEN`
4. Commit and return updated booking (slot becomes available again).

### 11.3 Failure/Edge Cases
- **Lock not acquired**: return 409 (client retries with backoff).
- **Slot already booked** (DB check): return 409.
- **Lock TTL expires mid-request**: DB transaction/unique constraint still prevents double booking; lock release is token-safe.
- **Server crash after DB commit before lock release**: Redis TTL auto-expires lock.
- **Config change after booking**: existing booking/slot remains valid; new config affects future generation only.

---

## 12. Frontend Design (Separate Codebase, Simple)

Follows `.cursor/rules/frontend-simplicity.mdc`: minimal plain HTML/CSS/JS module, no build step.

### 12.1 Suggested Structure (`frontend/`)
```text
frontend/
  index.html      # UI (login, clinics, slots, my bookings sections)
  style.css       # simple styling
  api.js          # all backend calls (single place)
  app.js          # DOM wiring / page logic
```

### 12.2 Key Screens (Single Page / Simple Sections)
1. **Login (username only)**: input `userName` -> calls `POST /users/login`, stores user in `localStorage`.
2. **Clinics**: lists clinics -> select one.
3. **Slots / Booking**: pick date, see OPEN/BOOKED slots, click Book.
4. **My Bookings**: shows **Current** and **Past** bookings; cancel button for current CONFIRMED booking.

### 12.3 `api.js` (centralized API calls)
```javascript
const BASE_URL = 'http://localhost:8080/api/v1';

async function request(path, options = {}) {
  const res = await fetch(`${BASE_URL}${path}`, {
    headers: { 'Content-Type': 'application/json', ...(options.headers || {}) },
    ...options,
  });
  const body = await res.json();
  console.log(options.method || 'GET', path, body); // debug visibility
  if (!res.ok || body.success === false) {
    throw new Error(body.error || `Request failed: ${res.status}`);
  }
  return body.data;
}

export const api = {
  login: (userName) => request('/users/login', { method: 'POST', body: JSON.stringify({ userName }) }),
  getClinics: () => request('/clinics'),
  getSlots: (clinicId, date) => request(`/clinics/${clinicId}/slots?date=${encodeURIComponent(date)}`),
  bookSlot: (payload) => request('/bookings', { method: 'POST', body: JSON.stringify(payload) }),
  myBookings: (userId) => request(`/bookings/my?userId=${encodeURIComponent(userId)}`),
  cancelBooking: (bookingId, userId) => request(`/bookings/${bookingId}/cancel`, { method: 'POST', body: JSON.stringify({ userId }) }),
};
```

> Errors are shown visibly in the UI (e.g., an error banner) and logged to console. Keep it simple.

---

## 13. Backend Design (Separate Codebase, Spring Boot)

### 13.1 Suggested Structure (`backend/`)
```text
backend/
  pom.xml
  src/main/java/com/example/slotbooking/
    SlotBookingApplication.java
    controller/
      UserController.java
      ClinicController.java
      SlotController.java
      BookingController.java
    service/
      UserService.java              # interface
      ClinicService.java
      SlotService.java
      BookingService.java
      SlotLockService.java          # interface (locking abstraction)
      impl/
        UserServiceImpl.java
        ClinicServiceImpl.java
        SlotServiceImpl.java
        BookingServiceImpl.java
        RedisSlotLockService.java   # Redis lock implementation
    repository/
      UserRepository.java
      ClinicRepository.java
      ClinicSlotConfigRepository.java
      SlotRepository.java
      BookingRepository.java
    model/
      User.java
      Clinic.java
      ClinicSlotConfig.java
      Slot.java
      Booking.java
      SlotStatus.java               # enum: OPEN, BOOKED
      BookingStatus.java            # enum: CONFIRMED, CANCELLED
    dto/
      ApiResponse.java              # uniform response envelope (record)
      UserLoginRequest.java
      UserResponse.java
      ClinicResponse.java
      SlotResponse.java
      BookingCreateRequest.java
      BookingResponse.java
      BookingListResponse.java      # current/past
    config/
      RedisConfig.java
      CorsConfig.java
      OpenApiConfig.java
    exception/
      BusinessException.java
      GlobalExceptionHandler.java
  src/main/resources/
    application.yml
    db/migration/                   # Flyway SQL (optional)
  .env.example (or use application.yml defaults)
```

### 13.2 SOLID + Design Patterns Used
- **Controller-Service-Repository layering** (SRP): controllers handle HTTP/validation only; services contain business logic; repositories handle DB access.
- **Dependency Inversion + Constructor Injection**: controllers depend on service interfaces; `BookingServiceImpl` depends on `SlotLockService`, repositories, etc. via constructor injection.
- **Strategy (lightweight)**: `SlotLockService` interface with `RedisSlotLockService` implementation (can swap to another lock provider without changing booking logic).
- **Facade-style orchestration**: `BookingServiceImpl` orchestrates lock + transaction + slot/booking updates in one place.
- **GlobalExceptionHandler (`@RestControllerAdvice`)**: single place for error mapping; controllers have no try/catch.
- **DTO records + `@Valid`**: request/response boundaries use records; JPA entities never returned directly.
- **Transactional integrity**: `@Transactional` on booking create/cancel service methods.

### 13.3 Backend Config (`application.yml` / env)
```yaml
server:
  port: 8080

spring:
  datasource:
    url: jdbc:mysql://localhost:3306/slot_booking
    username: root
    password: root
  jpa:
    hibernate:
      ddl-auto: update
  data:
    redis:
      host: localhost
      port: 6379

app:
  cors:
    allowed-origin: http://localhost:5500
  booking:
    hold-ttl-seconds: 120   # Redis TTL for slot hold during payment (config-driven)
```

### 13.3 Local Run (Docker Compose)
`docker-compose.yml` (at repo root or infra folder) should start:
- `mysql:8` (port 3306, volume for data)
- `redis:7` (port 6379)

Run order:
1. `docker compose up -d` (MySQL + Redis)
2. `cd backend && npm install && npm run db:migrate && npm run dev`
3. `cd frontend && npm install && npm run dev`

---

## 14. Key Architecture Decisions (Simple)
1. **MySQL as source of truth**: users, clinics, slots, bookings are stored in MySQL.
2. **Redis for locking only**: prevents two users booking same slot at the same time.
3. **Redis lock + DB transaction (both used)**:
   - Redis lock (`lock:slot:{slotId}`, `NX PX 10000`) handles concurrent requests fast.
   - MySQL transaction + `SELECT ... FOR UPDATE` + unique constraint ensures correctness even if lock expires.
4. **Separate frontend and backend codebases**: clear API contract, independent local run.
5. **Pre-ingested data**: clinics/slot configs/slots are inserted via seed or backend setup APIs (no admin UI).
6. **Materialized slots table**: slots are stored as rows with status (`OPEN`/`BOOKED`) for simple querying/updating.

---

## 15. Validation & Error Handling (Minimum)
- Validate required fields (`userName`, `clinicId`, `slotId`, `date`).
- Standard errors:
  - `404 NOT_FOUND` (user/clinic/slot not found)
  - `409 SLOT_ALREADY_BOOKED` (slot already taken)
  - `409 SLOT_LOCKED` (another booking in progress, retry)
  - `400 INVALID_REQUEST` (past slot / already cancelled / not owner)
- CORS allow `http://localhost:5173` for local frontend.

---

## 16. Local Run Plan
1. Start infra:
   - `docker compose up -d` (MySQL + Redis)
2. Backend (Spring Boot):
   - `cd backend`
   - configure `src/main/resources/application.yml` (or env vars) for MySQL/Redis
   - `mvn spring-boot:run`
   - Backend runs at `http://localhost:8080`
   - Swagger UI: `http://localhost:8080/swagger-ui.html`
3. Frontend (simple static):
   - `cd frontend`
   - serve static files (any simple way), e.g. `python3 -m http.server 5500`
   - open `http://localhost:5500`
   - `api.js` `BASE_URL` points to `http://localhost:8080/api/v1`
4. Pre-ingest data:
   - use seed SQL / Flyway / startup seeder, or call setup APIs (`POST /clinics`, `POST /clinics/{id}/slot-config`, `POST /clinics/{id}/slots/generate`).

---

## 17. Acceptance Criteria
- Frontend and backend are separate codebases and run on localhost.
- Backend is Java + Spring Boot with layered architecture (controller/service/repository/dto/config/exception), constructor injection, DTO records, `ApiResponse` envelope, and global exception handling.
- Swagger UI is available for backend APIs.
- User can log in using only `userName` (no password).
- User can select clinic -> select slot -> initiate booking -> go to mock payment page.
- Redis TTL hold lock prevents two users from reaching payment for the same slot at the same time; TTL is config-driven (`app.booking.hold-ttl-seconds`).
- Payment SUCCESS => booking `CONFIRMED`, slot `BOOKED`. Payment FAIL => booking `FAILED`, slot `OPEN`.
- If hold TTL expires without action, slot is released back to `OPEN` (stale hold cleaned up).
- User can view **current** and **past** bookings and cancel a confirmed booking.
# Slot Booking System (Minimal)

Simple clinic slot booking app:
- **Backend:** Java 17 + Spring Boot (MySQL + Redis)
- **Frontend:** Plain HTML/CSS/JS
- **Flow:** Login (username only) -> Select clinic -> Select slot -> Mock payment (Success/Fail) -> Booking confirmed/failed

## 1. Prerequisites
- Java 17+ (Java 21 recommended)
- Maven
- MySQL 8+
- Redis 7+
- Python 3 (for serving frontend static files)

## 2. Setup MySQL
Start MySQL and create database:

```sql
CREATE DATABASE IF NOT EXISTS slot_booking;
```

Update backend DB config in `backend/src/main/resources/application.yml` if needed:

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/slot_booking
    username: root
    password: <your-password>
```

> Note: On this machine MySQL was running on port `3307`, so `application.yml` may be set to `3307`. Use the port where your MySQL is running.

## 3. Setup Redis
Start Redis (default port `6379`):

```bash
redis-server
```

Check:

```bash
redis-cli ping
# PONG
```

Redis is used for slot hold locking (TTL-based) so two users cannot reach payment for the same slot.

Config (backend `application.yml`):

```yaml
app:
  booking:
    hold-ttl-seconds: 120
```

## 4. Run Backend (Spring Boot)
```bash
cd backend
mvn spring-boot:run
```

Backend runs at: `http://localhost:8080`  
Swagger UI: `http://localhost:8080/swagger-ui.html`

## 5. Run Frontend
```bash
cd frontend
python3 -m http.server 5500
```

Open: `http://localhost:5500`

## 6. Quick Test
1. Login with any username (no password)
2. Select a clinic and date
3. Click **Proceed to Payment** on an OPEN slot (slot becomes `HELD`)
4. Click **Mock Pay: SUCCESS** or **Mock Pay: FAIL**
5. Check **My Bookings** (current/past)

## APIs (main)
- `POST /api/v1/users/login`
- `GET /api/v1/clinics`
- `GET /api/v1/clinics/{clinicId}/slots?date=YYYY-MM-DD`
- `POST /api/v1/bookings/initiate`
- `POST /api/v1/bookings/{bookingId}/payment`
- `GET /api/v1/bookings/my?userId=...`
- `POST /api/v1/bookings/{bookingId}/cancel`

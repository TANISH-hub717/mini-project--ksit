# KSIT Campus Venue Booking System

Full-stack campus facility booking and event lifecycle management platform built for **K.S. Institute of Technology (KSIT)** with **React (Vite)** and **Spring Boot 3 (Java 21)**.

## Key Features
- **Venue Discovery & 360° Preview:** Search, filter, and sort venues with multi-image galleries and an interactive WebGL 360° equirectangular panorama viewer.
- **Interactive Campus Calendar:** Continuous 6-row monthly grid with month/year selectors, live event indicators (`LIVE NOW` / `NOT LIVE`), event-count cells, Day Details Panel, and direct slot preselection.
- **Whole-Day & Specific-Time Booking:** 24-hour 15-minute `TimeSlotPicker`, live overlap validation, KSIT reference generation (`KSIT-DDMMYY-CODE-NNNN`), and booking intent preservation through login.
- **Event Lifecycle & Notifications:** Faculty change requests (reschedule, venue change, cancellation), admin direct management, immutable audit history, and persistent notifications.

---

## Prerequisites
- **Java 21** (JDK 21)
- **Node.js 18+** and **npm**
- Git

---

## Quick Start for Teammates

### 1. Clone the Repository
```powershell
git clone https://github.com/TANISH-hub717/mini-project--ksit.git
cd mini-project--ksit
git checkout ui-ux-enhancement
```

### 2. Start the Backend (Spring Boot on port `8080`)

**Option A — Persistent File-Based H2 Database (Recommended for Demos):**
Keeps your bookings, venues, media, and approvals across restarts in `backend/data/campus_booking_db.mv.db`:
```powershell
cd backend
$env:SPRING_PROFILES_ACTIVE='h2file'
.\mvnw.cmd spring-boot:run
```

**Option B — Fresh In-Memory H2 Database (Default):**
Resets to a clean seeded state on every restart:
```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

### 3. Start the Frontend (Vite on port `5173`)
Open a second terminal:
```powershell
cd frontend
npm install
npm run dev
```

Open **`http://localhost:5173`** in your browser.

---

## Demo Accounts
When running with `h2`, `h2file`, or `dev` on an empty database, `DemoDataInitializer` automatically provisions:

| Role | Email | Password |
| :--- | :--- | :--- |
| **Admin** | `admin@campus.edu` | `Admin@123` |
| **Faculty** | `faculty@campus.edu` | `Faculty@123` |

---

## How Demo Data & Media Initialization Works
- **Automatic First-Run Seeding:** On an empty local database (`venue` and `booking` counts equal to `0`), [DemoDataInitializer.java](backend/src/main/java/com/campus/booking/config/DemoDataInitializer.java) loads the curated dataset from `backend/src/main/resources/seed/demo-seed.json`.
- **Bundled Venue Photos & 360° Panoramas:** Seed images and 360° panoramas under `backend/src/main/resources/seed/venue-media/` are copied automatically into `backend/uploads/venue-media/` so local media endpoints (`/api/venues/{id}/media/files/...`) work out of the box.
- **Non-Destructive / Repeatable:** If any venues or bookings already exist (for example, in an existing `h2file` database), seeding is skipped completely so local data is never overwritten.
- **Booking Reference Counter:** `booking_reference_counter` is initialized past the highest seeded reference (`KSIT-...-0003` -> `next_seq = 4`), preventing duplicate reference collisions on new bookings.

---

## Running Tests & Production Builds
```powershell
# Backend test suite
cd backend
.\mvnw.cmd test

# Frontend lint & build
cd frontend
npm run lint
npm run build
```

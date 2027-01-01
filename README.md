# CyberTrace India

**Online Scam Evidence Gathering & Investigation System**

[![Live Demo](https://img.shields.io/badge/Live%20Demo-cybertrace--india.web.app-1d4ed8?style=for-the-badge)](https://cybertrace-india.web.app)
[![GitHub Repository](https://img.shields.io/badge/GitHub-CyberTrace--India-181717?style=for-the-badge&logo=github)](https://github.com/Santhosh7700/CyberTrace-India)

> **Live Website:** https://cybertrace-india.web.app

> **Academic Disclaimer:** CyberTrace India is an independent academic project developed for educational and demonstration purposes. It is not an official government service and is not affiliated with or endorsed by any government agency or law enforcement authority. For urgent cyber fraud in India, call the **National Cybercrime Helpline: 1930** or visit **cybercrime.gov.in**.

---

## Project Overview

CyberTrace India is a full-stack web application designed to streamline online scam reporting, digital evidence management, case allocation, investigation tracking, and cross-case fraud indicator analysis. It provides dedicated, role-protected portals for **Citizens**, **Investigators**, and **Administrators**, backed by a secure Spring Boot REST API, PostgreSQL database, and private S3-compatible object storage.

---

## Key Features

- **Citizen Portal**
  - Account registration and JWT-based authentication
  - Structured scam report submission with suspect indicators (Phone, UPI, Email, URL)
  - Secure evidence file upload, preview, and download (with type, signature, and size validation)
  - Personal dashboard to track submitted reports and investigation status updates
- **Investigator Portal**
  - View only cases assigned to the authenticated investigator
  - Inspect full incident descriptions and attached evidence files (authenticated inline preview and download)
  - Update case statuses (forward and backward across supported stages) with a **mandatory reason**
  - View chronological case activity logs and investigation notes
  - Dedicated **Fraud Intelligence** section scoped strictly to the investigator's assigned cases (indicator matching across distinct reports, category summary, exact financial loss totals, and interactive network graph)
- **Admin Portal**
  - Manage investigator accounts (create, edit, activate/deactivate, and set availability: `AVAILABLE`, `BUSY`, `ON_LEAVE`)
  - View incoming unassigned reports and assigned cases
  - Allocate and reassign cases to eligible (`ACTIVE` + `AVAILABLE`) investigators
  - Inspect case details and attached evidence
  - Track complete assignment and reassignment history
- **Security & Access Control**
  - Stateless JWT authentication with BCrypt password hashing
  - Strict role-based authorization (`CITIZEN`, `INVESTIGATOR`, `ADMIN`)
  - Fraud Intelligence restricted exclusively to `INVESTIGATOR` accounts
  - Private evidence storage — all uploads, previews, and downloads are served through authenticated backend endpoints (no public bucket URLs or exposed storage paths)

---

## User Roles

| Role | Access & Responsibilities |
|------|---------------------------|
| **Citizen** (`/dashboard`) | Register/login, submit scam reports, upload supporting evidence, and track own report statuses and evidence. |
| **Investigator** (`/investigator`, `/intelligence`) | Login, inspect assigned cases and evidence, update investigation statuses with mandatory reasons, maintain notes/history, and use Fraud Intelligence scoped to assigned cases. |
| **Admin** (`/admin`) | Login, manage investigator accounts and availability, allocate/reassign cases, inspect incoming/assigned reports and evidence, and monitor assignment history. |

---

## Technology Stack

| Layer | Technologies |
|-------|--------------|
| **Frontend** | React, TypeScript, Vite, Tailwind CSS |
| **Backend** | Java 21, Spring Boot 3.4, Maven |
| **Database** | PostgreSQL, Spring Data JPA, Flyway |
| **Security** | Spring Security, JWT (JJWT), BCrypt |
| **Evidence Storage** | Local filesystem (dev/tests) / S3-compatible private storage (production) |

---

## Deployment Architecture

| Component | Service |
|-----------|---------|
| **Frontend** | Firebase Hosting (`https://cybertrace-india.web.app`) |
| **Backend** | Render (Docker — Java 21 Spring Boot) |
| **Database** | Neon PostgreSQL (with Flyway migrations) |
| **Evidence Storage** | Supabase Storage (private S3-compatible bucket) |

---

## Local Setup Instructions

### Prerequisites
- Node.js (LTS) & npm
- Java 21 & Maven
- PostgreSQL
- Git

### 1. Clone the repository
```bash
git clone https://github.com/Santhosh7700/CyberTrace-India.git
cd CyberTrace-India
```

### 2. Run the backend (Spring Boot)
Configure the required environment variables (for example in `backend/.env`, which is ignored by Git):
- `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD`
- `JWT_SECRET`, `JWT_EXPIRATION_MS`
- `CORS_ALLOWED_ORIGINS` (defaults to `http://localhost:5173`)
- `STORAGE_PROVIDER` (defaults to `local`; set to `s3` for Supabase/S3-compatible storage)
- `EVIDENCE_STORAGE_DIR` (defaults to `uploads/evidence` for local storage)

*(For S3-compatible storage when `STORAGE_PROVIDER=s3`: `S3_ENDPOINT`, `S3_REGION`, `S3_BUCKET`, `S3_ACCESS_KEY_ID`, `S3_SECRET_ACCESS_KEY`.)*

Start the backend:
```bash
mvn -f backend/pom.xml spring-boot:run
```

Run backend tests (uses isolated test database `cybertrace_india_test`):
```bash
mvn -f backend/pom.xml test
```

### 3. Run the frontend (React + Vite)
```bash
npm install
npm run dev
```

Open the local URL printed by Vite (commonly `http://localhost:5173`). By default, the frontend connects to `http://localhost:8080` unless `VITE_API_BASE_URL` is configured.

Build for production:
```bash
npm run build
```

---

## Repository Notes

- Never commit `.env` files, passwords, API keys, JWT secrets, database credentials, or real evidence files.
- Automated backend tests run against the isolated `cybertrace_india_test` database and do not modify development or production databases.

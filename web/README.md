# PlateScan ANPR — Web Backend & Admin Dashboard

Next.js 16 (App Router, TypeScript) system of record for the PlateScan ANPR mobile app.

The mobile app is a thin client: no user login is required to search. Each request carries a
stable device id + device name; the backend registers the device, calls the external vehicle
information service with a Bearer token that lives **only** in `.env.local`, persists vehicles
and documents in MySQL, and writes an audit row for every search. Devices can be suspended and
sent admin / customer / predefined push messages from the dashboard.

---

## Features

- **Dashboard auth** — username/password login with bcrypt hashes, short-lived JWT access
  tokens (default 1 hour), rotating opaque refresh tokens (30 days, hashed in DB), httpOnly
  cookies. (The mobile app does **not** require login to search.)
- **Device-based search** — `POST /api/vehicle/search` requires only `deviceId` + `deviceName`
  (no user auth). It calls the external service, upserts the vehicle and documents, derives
  document status, and logs the search (device, plate, status, summary, linked vehicle).
- **Devices & push messages** — devices register automatically on first search/heartbeat.
  Admins can suspend/reactivate a device and send admin / customer / predefined messages.
  A suspended device is rejected (HTTP 403) and its attempt is logged as `suspended`.
- **Vehicles & documents** — persisted in MySQL with document status derived from expiry dates
  (valid / expiring soon / expired). Supports admin queries such as *vehicles with expired
  documents* and *vehicles due for renewal this month*.
- **Admin dashboard** — overview stats, search-log explorer with filters, vehicle register with
  document status filters and detail view, user management, role/permission management, and CSV
  report exports.
- **RBAC** — roles and permissions stored in the database (see below).
- **CSV exports** — search logs, vehicle register, expired documents, expiring soon, renewals
  this month.

## Tech stack

- Next.js 16.5 (App Router, Turbopack) + TypeScript + React 19
- MySQL / MariaDB (localhost, user `root`, empty password by default)
- `mysql2`, `jose` (JWT), `bcryptjs`
- Plain CSS admin theme

---

## Quick start

Prerequisites: Node.js 20+ and a running MySQL/MariaDB server.

```powershell
cd web
npm install

# 1. Configure secrets
Copy-Item .env.example .env.local
# edit .env.local (DB credentials, AUTH_SECRET, SEED_ADMIN_*, VEHICLE_API_*)

# 2. Create the database, tables, roles, permissions and the first admin
npm run db:setup

# 3. Run (development)
npm run dev
# or production
npm run build
npm run start
```

Open <http://localhost:3000>. You will be redirected to `/login`.

### Production with PM2

`web/ecosystem.config.cjs` runs the production server with PM2: `next start` on `0.0.0.0:3000`
(reachable from phones on the LAN), loads `.env.local` automatically, restarts on crash, and
writes logs to `web/logs/`.

```powershell
cd web
npm ci                 # or npm install
npm run build
pm2 start ecosystem.config.cjs
pm2 save               # persist the process list
```

On Windows, enable start-on-login so the app comes back after a reboot:

```powershell
npm install -g pm2-windows-startup
pm2-startup install
pm2 save
```

Useful commands:

- `pm2 status` — process state
- `pm2 logs platescan-web` — live logs (also `web/logs/pm2-out.log` and `web/logs/pm2-error.log`)
- `pm2 reload ecosystem.config.cjs --update-env` — reload after rebuilding (`npm run build`)
- `pm2 restart platescan-web` / `pm2 stop platescan-web` / `pm2 delete platescan-web`
- `npm run start:pm2` / `npm run reload:pm2` — shortcuts from `web/package.json`

Change the port or bind address in `ecosystem.config.cjs` (`args` and `PORT`/`HOSTNAME`). If
phones on the LAN cannot reach the server, allow inbound TCP 3000 in Windows Defender Firewall.
Before exposing the dashboard over HTTPS, set `COOKIE_SECURE=true` in `.env.local`.

The first administrator is created from `.env.local`:

- username: `SEED_ADMIN_USERNAME` (`admin`)
- password: `SEED_ADMIN_PASSWORD`

Change these before exposing the server. You can also create more users in the dashboard.

### Database scripts

| Script | Purpose |
| --- | --- |
| `npm run db:migrate` | Applies `scripts/schema.sql` (creates the database and tables). |
| `npm run db:seed` | Upserts permissions, default roles and the initial administrator. Idempotent. |
| `npm run db:setup` | Runs migrate + seed. |
| `npm run db:recompute-status` | Recomputes stored `documents.status` from expiry dates. Run daily via cron/Task Scheduler. Queries also derive status live, so this is a convenience. |

---

## Environment variables (`.env.local`)

| Variable | Description |
| --- | --- |
| `DB_HOST`, `DB_PORT`, `DB_USER`, `DB_PASSWORD`, `DB_NAME` | MySQL connection. Default `127.0.0.1`, `3306`, `root`, empty, `platescan`. |
| `DB_ALLOW_PUBLIC_KEY_RETRIEVAL` | Default `true`. Fetches the server's RSA public key so MySQL 8's `caching_sha2_password` works over a non-TLS connection (needed on many production servers). Set `false` when connecting over TLS and you want this disabled. |
| `DB_SSL` | Set `true` to connect to MySQL over TLS. |
| `DB_SSL_CA` | Optional path to a CA certificate (PEM) used to verify the MySQL server certificate when `DB_SSL=true`. |
| `DB_SSL_REJECT_UNAUTHORIZED` | Override certificate verification for the MySQL TLS connection. Default: `true` when `DB_SSL_CA` is set, otherwise `false` (encrypted but unverified). |
| `AUTH_SECRET` | Long random secret used to sign JWTs. Required. |
| `ACCESS_TOKEN_TTL_SECONDS` | Access-token lifetime in seconds (default `3600`). |
| `REFRESH_TOKEN_TTL_SECONDS` | Refresh-token lifetime in seconds (default `2592000` = 30 days). |
| `SEED_ADMIN_USERNAME`, `SEED_ADMIN_PASSWORD`, `SEED_ADMIN_EMAIL`, `SEED_ADMIN_FULLNAME` | Initial administrator created by `db:seed`. |
| `VEHICLE_API_BASE_URL` | External vehicle service base, e.g. `https://services.mva.ng`. |
| `VEHICLE_API_TOKEN` | Bearer token for the external service. **Server-only — never sent to the mobile app.** |
| `EXPIRING_SOON_DAYS` | A document expiring within this many days is `expiring_soon` (default `30`). |
| `COOKIE_SECURE` | Set to `true` when serving the dashboard over HTTPS (default not set / `false` for local HTTP). |
| `APP_URL` | Public URL of this app (documentation / links). |

> **Troubleshooting `PUBLIC_KEY_RETRIEVAL_NOT_ALLOWED`:** MySQL 8 (`caching_sha2_password`)
> cannot complete authentication over plain TCP without the server's RSA public key. The app
> and all `scripts/*.mjs` DB scripts now set `allowPublicKeyRetrieval` from
> `DB_ALLOW_PUBLIC_KEY_RETRIEVAL` (default `true`). If you set it to `false`, enable TLS
> (`DB_SSL=true`, ideally with `DB_SSL_CA`) instead. `DB_PASSWORD` must be set correctly for the
> production MySQL user.

---

## Database schema

- `roles` — role name + description.
- `permissions` — permission codes (`dashboard.view`, `vehicle.search`, `search_logs.read`,
  `vehicles.read`, `vehicles.manage`, `devices.read`, `devices.manage`, `messages.send`,
  `users.manage`, `roles.manage`, `reports.export`).
- `role_permissions` — role ↔ permission mapping.
- `users` — username, email, full name, bcrypt hash, role, status (`active` / `disabled`),
  last login timestamps.
- `refresh_tokens` — hashed rotating refresh tokens with device metadata, expiry and revocation.
- `vehicles` — plate number (normalised uppercase alphanumeric, unique), owner fields,
  registration date, status, raw external payload, last checked, timestamps.
- `documents` — vehicle, document type, issue date, expiry date, derived status
  (`valid` / `expired` / `expiring_soon`), renewal date, source, duration (months), timestamps.
  Unique on `(vehicle_id, document_type)`.
- `search_logs` — user (nullable, legacy), device id/name, plate, timestamp, status
  (`success` / `not_found` / `error` / `suspended`), result summary, linked vehicle, and the
  device location snapshot attached to that request (`latitude`, `longitude`,
  `location_accuracy_m`).
- `devices` — device id (unique), device name, model/OS/app version, status (`active` /
  `suspended`), suspended reason/time, last seen, last known GPS location (`latitude`,
  `longitude`, `location_accuracy_m`, `location_updated_at`), timestamps. The device detail page
  shows the last known location on an OpenStreetMap map when coordinates are available.
- `message_templates` — predefined messages (`template_key`, category, title, body).
- `device_messages` — targeted push messages: device, category (`admin` / `customer` /
  `predefined`), title, body, template key, created by, delivered/read timestamps.

**Document status rule** (`src/lib/documents.ts` and SQL queries):

- `expiry_date < today` → `expired`
- `expiry_date <= today + EXPIRING_SOON_DAYS` → `expiring_soon`
- otherwise → `valid`

`issue_date` is derived as `expiry_date − durationInMonth` when the external service
provides a duration. `renewal_date` is set to the expiry date.

---

## API reference

All responses are JSON and include `success`. Errors return `{ "success": false, "error": "..." }`.
Authenticate with `Authorization: Bearer <accessToken>` (mobile) or the httpOnly session
cookies set by login (dashboard).

### Auth

| Method | Path | Body | Notes |
| --- | --- | --- | --- |
| `POST` | `/api/auth/login` | `{ username, password, deviceId?, deviceName? }` | Returns `accessToken`, `expiresIn`, `refreshToken`, `user` (with permissions) and sets cookies. |
| `POST` | `/api/auth/refresh` | `{ refreshToken?, deviceId?, deviceName? }` | Rotates the refresh token; returns a new access token. Also accepts the refresh cookie. |
| `POST` | `/api/auth/logout` | `{ refreshToken? }` | Revokes the refresh token and clears cookies. |
| `GET` | `/api/auth/me` | — | Returns the authenticated user. |

### Device endpoints (no user login)

| Method | Path | Body | Notes |
| --- | --- | --- | --- |
| `POST` | `/api/device/poll` | `{ deviceId, deviceName?, model?, osVersion?, appVersion?, latitude?, longitude?, locationAccuracy? }` | Registers/refreshes the device (and updates its last known location when coordinates are sent); returns `{ device: { status, suspendedReason }, messages: [...] }` and marks messages delivered. |
| `POST` | `/api/device/messages/ack` | `{ deviceId, messageIds: number[] }` | Marks messages as read. |

### Mobile search

`POST /api/vehicle/search` — no login required; requires `deviceId` + `deviceName`. Body:

```json
{
  "plate": "GWA 277 BR",
  "deviceId": "device-uuid",
  "deviceName": "Pixel 8",
  "latitude": 9.0765,
  "longitude": 7.3986,
  "locationAccuracy": 12.5
}
```

`latitude`, `longitude` and `locationAccuracy` are optional (present when the mobile app has
location permission). They update the device's last known location, which administrators can view
on the map in **Dashboard → Devices → device detail**, and every search-log row stores the
coordinates that were attached to that request (shown in **Search logs** and included in the
search-logs CSV export).

Response:

```json
{
  "success": true,
  "status": "success",
  "plate": "GWA277BR",
  "message": "Services found...",
  "vehicle": { "id": 1, "plateNumber": "GWA277BR", "status": "active", "lastCheckedAt": "..." },
  "documents": [
    {
      "id": 1,
      "documentType": "Proof of Ownership Certificate",
      "issueDate": "2026-11-30",
      "expiryDate": "2027-11-30",
      "status": "valid",
      "renewalDate": "2027-11-30",
      "dataSource": "FCT",
      "durationMonths": 12
    }
  ],
  "searchLogId": 1,
  "searchedAt": "..."
}
```

`status` is `success`, `not_found` (200), `suspended` (403 when the device is suspended) or
`error` (502 for upstream failures, 400 for an invalid plate). Every attempt is written to
`search_logs` with the device id and name.

### Admin API

| Method | Path | Permission | Notes |
| --- | --- | --- | --- |
| `GET` | `/api/search-logs` | `search_logs.read` | Filters: `user`, `plate`, `status`, `from`, `to`, `page`, `pageSize` (max 100). |
| `GET` | `/api/vehicles` | `vehicles.read` | Filters: `plate`, `documentStatus` (`valid` / `expiring_soon` / `expired`), `dueRenewal` (`this_month` / `next_30_days`), `page`, `pageSize`. |
| `GET` | `/api/vehicles/[id]` | `vehicles.read` | Vehicle, documents (status computed live), recent searches. |
| `GET` | `/api/devices` | `devices.read` | Registered devices with search/message counts. Filters: `search`, `status`, `page`, `pageSize`. |
| `GET` | `/api/devices/[id]` | `devices.read` | Device info, recent searches, messages sent. |
| `PATCH` | `/api/devices/[id]` | `devices.manage` | `{ status: "active" | "suspended", suspendedReason? }`. |
| `POST` | `/api/devices/[id]/messages` | `messages.send` | Send a message: `{ title?, body?, category?: "admin"|"customer"|"predefined", templateKey? }`. |
| `GET` | `/api/messages` | `devices.read` or `messages.send` | List sent messages (`deviceId`, `category`, `page`, `pageSize`). |
| `GET` | `/api/messages/templates` | `devices.read` or `messages.send` | Predefined message templates. |
| `GET` | `/api/users` | `users.manage` | List users with roles. |
| `POST` | `/api/users` | `users.manage` | Create user: `{ username, password, fullName?, email?, roleId | role? }`. |
| `PATCH` | `/api/users/[id]` | `users.manage` | Update `fullName`, `email`, `roleId`/`role`, `status`, `password`. |
| `DELETE` | `/api/users/[id]` | `users.manage` | Delete user (cannot delete self or the last admin). |
| `GET` | `/api/roles` | `roles.manage` or `users.manage` | Roles with permission codes and user counts. |
| `POST` | `/api/roles` | `roles.manage` | Create role `{ name, description?, permissions? }`. |
| `PATCH` | `/api/roles/[id]` | `roles.manage` | Update name/description/permissions. |
| `DELETE` | `/api/roles/[id]` | `roles.manage` | Delete role (not `admin`, no assigned users). |
| `GET` | `/api/permissions` | `roles.manage` or `users.manage` | List all permission codes. |
| `GET` | `/api/reports/export` | `reports.export` | `report=search-logs | vehicles | expired-documents | expiring-soon | renewals-this-month`. Returns CSV. |

Example:

```powershell
$login = Invoke-RestMethod -Uri http://localhost:3000/api/auth/login -Method Post -ContentType 'application/json' -Body '{"username":"admin","password":"<password>"}'
$h = @{ Authorization = "Bearer $($login.accessToken)" }

Invoke-RestMethod -Uri http://localhost:3000/api/vehicle/search -Method Post -Headers $h -ContentType 'application/json' -Body '{"plate":"GWA277BR","deviceId":"demo","deviceName":"Demo Phone"}'
Invoke-RestMethod -Uri "http://localhost:3000/api/search-logs?page=1&pageSize=10" -Headers $h
Invoke-RestMethod -Uri "http://localhost:3000/api/vehicles?documentStatus=expired" -Headers $h
Invoke-WebRequest -Uri "http://localhost:3000/api/reports/export?report=expired-documents" -Headers $h -OutFile expired.csv
```

---

## Roles & permissions

Seeded roles:

- **admin** — all permissions. The admin role is locked in the UI to prevent lockout.
- **operator** — `dashboard.view`, `vehicle.search`, `search_logs.read`, `vehicles.read`, `devices.read`, `messages.send`, `reports.export`.
- **viewer** — `dashboard.view`, `search_logs.read`, `vehicles.read`, `devices.read`.

Permissions are editable per role on the **Roles & permissions** page. Users can be created,
reassigned and disabled on the **Users** page.

---

## Dashboard pages

- `/login` — sign in
- `/dashboard` — overview stats, recent searches, expired documents, renewals this month
- `/dashboard/search-logs` — filterable search audit log + CSV export
- `/dashboard/vehicles` — vehicle register with document status filters + CSV export
- `/dashboard/vehicles/[id]` — vehicle information, documents, linked searches
- `/dashboard/devices` — registered devices, suspend/activate, send messages, recent messages
- `/dashboard/devices/[id]` — device information, recent searches, messages sent
- `/dashboard/users` — create/edit/disable/delete users
- `/dashboard/roles` — create/edit/delete roles and permissions
- `/dashboard/reports` — CSV report downloads

---

## Mobile app integration

The Android app in the parent folder uses this backend:

- **No login is required to search.** The app generates a stable device id on first launch
  and sends `deviceId` + `deviceName` with every search and heartbeat.
- The **Search** button on the recognition result panel calls `POST /api/vehicle/search`.
- The app polls `POST /api/device/poll` on startup and every 60 seconds: it learns whether the
  device is suspended (shown as a banner, searches disabled) and receives admin/customer/
  predefined push messages as dialogs. Messages are acknowledged with
  `POST /api/device/messages/ack`.
- The app's server is **`https://enforcement.mva.ng`**, compiled in from `gradle.properties`
  (`platescan.apiBaseUrl`; override for local development, e.g. `http://10.0.2.2:3000` on an
  emulator). The address is not shown or editable in the app's Settings — users only see the
  device name and device id there.
- When location permission is granted, every search and heartbeat includes the device's
  latitude, longitude and accuracy. Admins see the last known position on an OpenStreetMap map
  in **Dashboard → Devices → device detail** (plus links to open it in Google Maps /
  OpenStreetMap). The map is an embedded OpenStreetMap iframe and needs no API key.
- The external Bearer token is never present in the mobile app.

> Debug Android builds allow cleartext HTTP for local development. Release builds keep
> cleartext disabled — deploy the backend behind HTTPS before shipping a release app, and
> set `COOKIE_SECURE=true` on the server when serving the dashboard over HTTPS.

---

## Security notes

- Secrets (`AUTH_SECRET`, `VEHICLE_API_TOKEN`, admin seed password) live only in `.env.local`
  and are never exposed to the mobile app or the browser.
- Dashboard access tokens are short-lived JWTs; refresh tokens are random, stored hashed,
  rotated on use, and revocable. Disabling a user or changing their role takes effect
  immediately because permissions are loaded from the database on every request.
- Mobile searches are device-based (no user login). The device id is a random 32-character
  value stored on the device and should be treated as a credential; suspend suspicious devices
  from the dashboard.
- Dashboard cookies are `httpOnly` and `sameSite=lax`. Set `COOKIE_SECURE=true` behind HTTPS.
- Passwords are bcrypt-hashed (cost 10).
- Production checklist: change `AUTH_SECRET`, change the admin password, set `COOKIE_SECURE=true`,
  terminate TLS in front of the app, restrict DB credentials, and schedule
  `npm run db:recompute-status` daily.

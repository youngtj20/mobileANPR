import crypto from "node:crypto";
import bcrypt from "bcryptjs";
import { SignJWT, jwtVerify } from "jose";
import { cookies } from "next/headers";
import { execute, query } from "./db";
import type { SessionUser } from "./types";

export const ACCESS_COOKIE = "ps_access";
export const REFRESH_COOKIE = "ps_refresh";

function intFromEnv(name: string, fallback: number, min: number): number {
  const value = Number(process.env[name]);
  if (!Number.isFinite(value) || value < min) return fallback;
  return Math.floor(value);
}

export const ACCESS_TTL_SECONDS = intFromEnv("ACCESS_TOKEN_TTL_SECONDS", 3600, 60);
export const REFRESH_TTL_SECONDS = intFromEnv("REFRESH_TOKEN_TTL_SECONDS", 2592000, 300);

function secretKey(): Uint8Array {
  const secret = process.env.AUTH_SECRET;
  if (!secret || secret.length < 16) {
    throw new Error("AUTH_SECRET is not configured");
  }
  return new TextEncoder().encode(secret);
}

// ---------------------------------------------------------------------------------------------
// Passwords
// ---------------------------------------------------------------------------------------------

export async function hashPassword(password: string): Promise<string> {
  return bcrypt.hash(password, 10);
}

export async function verifyPassword(password: string, hash: string): Promise<boolean> {
  return bcrypt.compare(password, hash);
}

// ---------------------------------------------------------------------------------------------
// Access tokens (JWT)
// ---------------------------------------------------------------------------------------------

export async function signAccessToken(user: { id: number; username: string }): Promise<string> {
  const nowSeconds = Math.floor(Date.now() / 1000);
  return new SignJWT({ username: user.username })
    .setProtectedHeader({ alg: "HS256" })
    .setSubject(String(user.id))
    .setIssuedAt(nowSeconds)
    .setExpirationTime(nowSeconds + ACCESS_TTL_SECONDS)
    .sign(secretKey());
}

export async function verifyAccessToken(
  token: string,
): Promise<{ userId: number; username: string } | null> {
  try {
    const { payload } = await jwtVerify(token, secretKey());
    const userId = Number(payload.sub);
    if (!Number.isFinite(userId)) return null;
    return { userId, username: String(payload.username ?? "") };
  } catch {
    return null;
  }
}

// ---------------------------------------------------------------------------------------------
// Refresh tokens (opaque, hashed in DB)
// ---------------------------------------------------------------------------------------------

function hashRefreshToken(token: string): string {
  return crypto.createHash("sha256").update(token).digest("hex");
}

export async function createRefreshToken(input: {
  userId: number;
  deviceId?: string | null;
  deviceName?: string | null;
  userAgent?: string | null;
  ip?: string | null;
}): Promise<{ token: string; expiresIn: number }> {
  const token = crypto.randomBytes(48).toString("hex");
  await execute(
    `INSERT INTO refresh_tokens (user_id, token_hash, device_id, device_name, user_agent, ip, expires_at)
     VALUES (?, ?, ?, ?, ?, ?, DATE_ADD(NOW(), INTERVAL ${REFRESH_TTL_SECONDS} SECOND))`,
    [
      input.userId,
      hashRefreshToken(token),
      input.deviceId ?? null,
      input.deviceName ?? null,
      input.userAgent ?? null,
      input.ip ?? null,
    ],
  );
  return { token, expiresIn: REFRESH_TTL_SECONDS };
}

export async function consumeRefreshToken(token: string): Promise<{
  userId: number;
  deviceId: string | null;
  deviceName: string | null;
} | null> {
  const hash = hashRefreshToken(token);
  const rows = await query<{
    id: number;
    user_id: number;
    device_id: string | null;
    device_name: string | null;
  }>(
    `SELECT id, user_id, device_id, device_name FROM refresh_tokens
     WHERE token_hash = ? AND revoked_at IS NULL AND expires_at > NOW() LIMIT 1`,
    [hash],
  );
  const row = rows[0];
  if (!row) return null;
  await execute("UPDATE refresh_tokens SET revoked_at = NOW() WHERE id = ?", [row.id]);
  return {
    userId: Number(row.user_id),
    deviceId: row.device_id,
    deviceName: row.device_name,
  };
}

export async function revokeRefreshToken(token: string): Promise<void> {
  await execute(
    "UPDATE refresh_tokens SET revoked_at = NOW() WHERE token_hash = ? AND revoked_at IS NULL",
    [hashRefreshToken(token)],
  );
}

// ---------------------------------------------------------------------------------------------
// User / session resolution
// ---------------------------------------------------------------------------------------------

type UserWithRoleRow = {
  id: number;
  username: string;
  email: string | null;
  full_name: string | null;
  role_id: number;
  role_name: string;
  status: "active" | "disabled";
};

export async function loadSessionUser(userId: number): Promise<SessionUser | null> {
  const rows = await query<UserWithRoleRow>(
    `SELECT u.id, u.username, u.email, u.full_name, u.role_id, u.status, r.name AS role_name
     FROM users u JOIN roles r ON r.id = u.role_id
     WHERE u.id = ? LIMIT 1`,
    [userId],
  );
  const row = rows[0];
  if (!row || row.status !== "active") return null;

  const permissionRows = await query<{ code: string }>(
    `SELECT p.code FROM role_permissions rp JOIN permissions p ON p.id = rp.permission_id
     WHERE rp.role_id = ?`,
    [row.role_id],
  );

  return {
    id: Number(row.id),
    username: row.username,
    fullName: row.full_name,
    email: row.email,
    roleId: Number(row.role_id),
    roleName: row.role_name,
    permissions: permissionRows.map((p) => p.code),
  };
}

export function extractBearerToken(request: Request): string | null {
  const header = request.headers.get("authorization");
  if (!header) return null;
  const match = /^Bearer\s+(.+)$/i.exec(header.trim());
  return match ? match[1].trim() : null;
}

export function readCookieHeader(request: Request, name: string): string | null {
  const header = request.headers.get("cookie");
  if (!header) return null;
  for (const part of header.split(";")) {
    const index = part.indexOf("=");
    if (index === -1) continue;
    const key = part.slice(0, index).trim();
    if (key === name) {
      try {
        return decodeURIComponent(part.slice(index + 1).trim());
      } catch {
        return part.slice(index + 1).trim();
      }
    }
  }
  return null;
}

/** Verifies the access token (Bearer header or cookie) and loads a fresh, active user. */
export async function authenticateRequest(request: Request): Promise<SessionUser | null> {
  const token = extractBearerToken(request) ?? readCookieHeader(request, ACCESS_COOKIE);
  if (!token) return null;
  const claims = await verifyAccessToken(token);
  if (!claims) return null;
  return loadSessionUser(claims.userId);
}

/** Reads the session from cookies in a Server Component (requires `instant = false`). */
export async function getSessionUser(): Promise<SessionUser | null> {
  const cookieStore = await cookies();
  const token = cookieStore.get(ACCESS_COOKIE)?.value;
  if (!token) return null;
  const claims = await verifyAccessToken(token);
  if (!claims) return null;
  return loadSessionUser(claims.userId);
}

// ---------------------------------------------------------------------------------------------
// Cookie helpers (usable in Route Handlers)
// ---------------------------------------------------------------------------------------------

function baseCookieOptions() {
  return {
    httpOnly: true,
    sameSite: "lax" as const,
    secure: process.env.COOKIE_SECURE === "true",
    path: "/",
  };
}

export function accessCookieOptions() {
  return { ...baseCookieOptions(), maxAge: ACCESS_TTL_SECONDS };
}

export function refreshCookieOptions() {
  return { ...baseCookieOptions(), maxAge: REFRESH_TTL_SECONDS };
}

export async function setAuthCookies(accessToken: string, refreshToken: string): Promise<void> {
  const store = await cookies();
  store.set(ACCESS_COOKIE, accessToken, accessCookieOptions());
  store.set(REFRESH_COOKIE, refreshToken, refreshCookieOptions());
}

export async function clearAuthCookies(): Promise<void> {
  const store = await cookies();
  store.set(ACCESS_COOKIE, "", { ...accessCookieOptions(), maxAge: 0 });
  store.set(REFRESH_COOKIE, "", { ...refreshCookieOptions(), maxAge: 0 });
}

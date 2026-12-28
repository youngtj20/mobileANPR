import { authenticateRequest, hashPassword } from "@/lib/auth";
import { execute, query } from "@/lib/db";
import { errorResponse, jsonResponse, readJsonBody } from "@/lib/http";
import { PERMISSIONS, hasPermission } from "@/lib/permissions";
import { listUsers } from "@/lib/queries";

type CreateUserBody = {
  username?: string;
  password?: string;
  fullName?: string;
  email?: string;
  roleId?: number;
  role?: string;
};

export async function GET(request: Request) {
  const actor = await authenticateRequest(request);
  if (!actor) {
    return errorResponse("Authentication required", 401);
  }
  if (!hasPermission(actor, PERMISSIONS.USERS_MANAGE)) {
    return errorResponse("Permission denied", 403);
  }
  const users = await listUsers();
  return jsonResponse({ success: true, users });
}

export async function POST(request: Request) {
  const actor = await authenticateRequest(request);
  if (!actor) {
    return errorResponse("Authentication required", 401);
  }
  if (!hasPermission(actor, PERMISSIONS.USERS_MANAGE)) {
    return errorResponse("Permission denied", 403);
  }

  const body = await readJsonBody<CreateUserBody>(request);
  const username = (body?.username ?? "").trim();
  const password = body?.password ?? "";

  if (!username) return errorResponse("Username is required", 400);
  if (password.length < 6) return errorResponse("Password must be at least 6 characters", 400);

  let roleId: number | null = null;
  if (body?.roleId !== undefined) {
    const rows = await query<{ id: number }>("SELECT id FROM roles WHERE id = ? LIMIT 1", [body.roleId]);
    roleId = rows[0]?.id ?? null;
  } else if (body?.role) {
    const rows = await query<{ id: number }>("SELECT id FROM roles WHERE name = ? LIMIT 1", [body.role]);
    roleId = rows[0]?.id ?? null;
  } else {
    const rows = await query<{ id: number }>("SELECT id FROM roles WHERE name = 'viewer' LIMIT 1");
    roleId = rows[0]?.id ?? null;
  }
  if (!roleId) return errorResponse("A valid role is required", 400);

  const existing = await query<{ id: number }>("SELECT id FROM users WHERE username = ? LIMIT 1", [username]);
  if (existing.length) return errorResponse("That username is already taken", 409);

  const hash = await hashPassword(password);
  const result = await execute(
    "INSERT INTO users (username, email, full_name, password_hash, role_id, status) VALUES (?, ?, ?, ?, ?, 'active')",
    [
      username,
      (body?.email ?? "").trim() || null,
      (body?.fullName ?? "").trim() || null,
      hash,
      roleId,
    ],
  );

  const created = (await listUsers()).find((u) => Number(u.id) === Number(result.insertId)) ?? null;
  return jsonResponse({ success: true, user: created }, 201);
}

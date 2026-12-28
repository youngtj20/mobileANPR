import { authenticateRequest, hashPassword } from "@/lib/auth";
import { execute, query } from "@/lib/db";
import { errorResponse, jsonResponse, readJsonBody } from "@/lib/http";
import { PERMISSIONS, hasPermission } from "@/lib/permissions";
import { listUsers } from "@/lib/queries";

type UpdateUserBody = {
  fullName?: string;
  email?: string;
  roleId?: number;
  role?: string;
  status?: "active" | "disabled";
  password?: string;
};

export async function PATCH(request: Request, { params }: { params: Promise<{ id: string }> }) {
  const actor = await authenticateRequest(request);
  if (!actor) {
    return errorResponse("Authentication required", 401);
  }
  if (!hasPermission(actor, PERMISSIONS.USERS_MANAGE)) {
    return errorResponse("Permission denied", 403);
  }

  const { id } = await params;
  const userId = Number(id);
  if (!Number.isInteger(userId) || userId <= 0) {
    return errorResponse("Invalid user id", 400);
  }

  const existingRows = await query<{ id: number }>("SELECT id FROM users WHERE id = ? LIMIT 1", [userId]);
  if (!existingRows[0]) {
    return errorResponse("User not found", 404);
  }

  const body = await readJsonBody<UpdateUserBody>(request);
  if (!body) return errorResponse("Invalid request body", 400);

  const sets: string[] = [];
  const values: unknown[] = [];

  if (body.fullName !== undefined) {
    sets.push("full_name = ?");
    values.push(body.fullName.trim() || null);
  }
  if (body.email !== undefined) {
    sets.push("email = ?");
    values.push(body.email.trim() || null);
  }
  if (body.roleId !== undefined || body.role !== undefined) {
    let roleId: number | null = null;
    if (body.roleId !== undefined) {
      const rows = await query<{ id: number }>("SELECT id FROM roles WHERE id = ? LIMIT 1", [body.roleId]);
      roleId = rows[0]?.id ?? null;
    } else if (body.role) {
      const rows = await query<{ id: number }>("SELECT id FROM roles WHERE name = ? LIMIT 1", [body.role]);
      roleId = rows[0]?.id ?? null;
    }
    if (!roleId) return errorResponse("A valid role is required", 400);
    sets.push("role_id = ?");
    values.push(roleId);
  }
  if (body.status !== undefined) {
    if (body.status !== "active" && body.status !== "disabled") {
      return errorResponse("Status must be active or disabled", 400);
    }
    if (userId === actor.id && body.status === "disabled") {
      return errorResponse("You cannot disable your own account", 400);
    }
    sets.push("status = ?");
    values.push(body.status);
  }
  if (body.password !== undefined && body.password !== "") {
    if (body.password.length < 6) {
      return errorResponse("Password must be at least 6 characters", 400);
    }
    sets.push("password_hash = ?");
    values.push(await hashPassword(body.password));
  }

  if (sets.length === 0) {
    return errorResponse("Nothing to update", 400);
  }

  values.push(userId);
  await execute(
    `UPDATE users SET ${sets.join(", ")}, updated_at = CURRENT_TIMESTAMP WHERE id = ?`,
    values,
  );

  const updated = (await listUsers()).find((u) => Number(u.id) === userId) ?? null;
  return jsonResponse({ success: true, user: updated });
}

export async function DELETE(request: Request, { params }: { params: Promise<{ id: string }> }) {
  const actor = await authenticateRequest(request);
  if (!actor) {
    return errorResponse("Authentication required", 401);
  }
  if (!hasPermission(actor, PERMISSIONS.USERS_MANAGE)) {
    return errorResponse("Permission denied", 403);
  }

  const { id } = await params;
  const userId = Number(id);
  if (!Number.isInteger(userId) || userId <= 0) {
    return errorResponse("Invalid user id", 400);
  }
  if (userId === actor.id) {
    return errorResponse("You cannot delete your own account", 400);
  }

  const rows = await query<{ id: number; role_name: string }>(
    "SELECT u.id, r.name AS role_name FROM users u JOIN roles r ON r.id = u.role_id WHERE u.id = ? LIMIT 1",
    [userId],
  );
  const target = rows[0];
  if (!target) {
    return errorResponse("User not found", 404);
  }

  if (target.role_name === "admin") {
    const countRows = await query<{ total: number }>(
      "SELECT COUNT(*) AS total FROM users u JOIN roles r ON r.id = u.role_id WHERE r.name = 'admin'",
    );
    if (Number(countRows[0]?.total ?? 0) <= 1) {
      return errorResponse("Cannot delete the last administrator", 400);
    }
  }

  await execute("DELETE FROM users WHERE id = ?", [userId]);
  return jsonResponse({ success: true });
}

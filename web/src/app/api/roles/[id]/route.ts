import { authenticateRequest } from "@/lib/auth";
import { execute, query } from "@/lib/db";
import { errorResponse, jsonResponse, readJsonBody } from "@/lib/http";
import { PERMISSIONS, hasPermission } from "@/lib/permissions";
import { listRoles } from "@/lib/queries";

type RoleUpdateBody = {
  name?: string;
  description?: string;
  permissions?: unknown;
};

export async function PATCH(request: Request, { params }: { params: Promise<{ id: string }> }) {
  const actor = await authenticateRequest(request);
  if (!actor) {
    return errorResponse("Authentication required", 401);
  }
  if (!hasPermission(actor, PERMISSIONS.ROLES_MANAGE)) {
    return errorResponse("Permission denied", 403);
  }

  const { id } = await params;
  const roleId = Number(id);
  if (!Number.isInteger(roleId) || roleId <= 0) {
    return errorResponse("Invalid role id", 400);
  }

  const existingRows = await query<{ id: number; name: string }>(
    "SELECT id, name FROM roles WHERE id = ? LIMIT 1",
    [roleId],
  );
  const existing = existingRows[0];
  if (!existing) {
    return errorResponse("Role not found", 404);
  }

  const body = await readJsonBody<RoleUpdateBody>(request);
  if (!body) return errorResponse("Invalid request body", 400);

  if (body.name !== undefined) {
    const name = body.name.trim();
    if (!name) return errorResponse("Role name cannot be empty", 400);
    if (name !== existing.name) {
      const duplicate = await query<{ id: number }>(
        "SELECT id FROM roles WHERE name = ? AND id <> ? LIMIT 1",
        [name, roleId],
      );
      if (duplicate.length) return errorResponse("A role with that name already exists", 409);
      await execute("UPDATE roles SET name = ? WHERE id = ?", [name, roleId]);
    }
  }

  if (body.description !== undefined) {
    await execute("UPDATE roles SET description = ? WHERE id = ?", [
      body.description.trim() || null,
      roleId,
    ]);
  }

  if (body.permissions !== undefined) {
    if (!Array.isArray(body.permissions)) {
      return errorResponse("permissions must be an array", 400);
    }
    const permRows = await query<{ id: number; code: string }>("SELECT id, code FROM permissions");
    const validIds = body.permissions
      .filter((code): code is string => typeof code === "string")
      .map((code) => permRows.find((p) => p.code === code)?.id)
      .filter((permId): permId is number => typeof permId === "number");

    await execute("DELETE FROM role_permissions WHERE role_id = ?", [roleId]);
    for (const permId of validIds) {
      await execute(
        "INSERT IGNORE INTO role_permissions (role_id, permission_id) VALUES (?, ?)",
        [roleId, permId],
      );
    }
  }

  const role = (await listRoles()).find((r) => Number(r.id) === roleId) ?? null;
  return jsonResponse({ success: true, role });
}

export async function DELETE(request: Request, { params }: { params: Promise<{ id: string }> }) {
  const actor = await authenticateRequest(request);
  if (!actor) {
    return errorResponse("Authentication required", 401);
  }
  if (!hasPermission(actor, PERMISSIONS.ROLES_MANAGE)) {
    return errorResponse("Permission denied", 403);
  }

  const { id } = await params;
  const roleId = Number(id);
  if (!Number.isInteger(roleId) || roleId <= 0) {
    return errorResponse("Invalid role id", 400);
  }

  const existingRows = await query<{ id: number; name: string }>(
    "SELECT id, name FROM roles WHERE id = ? LIMIT 1",
    [roleId],
  );
  const existing = existingRows[0];
  if (!existing) {
    return errorResponse("Role not found", 404);
  }
  if (existing.name === "admin") {
    return errorResponse("The admin role cannot be deleted", 400);
  }

  const usageRows = await query<{ total: number }>(
    "SELECT COUNT(*) AS total FROM users WHERE role_id = ?",
    [roleId],
  );
  if (Number(usageRows[0]?.total ?? 0) > 0) {
    return errorResponse("Reassign the users on this role before deleting it", 409);
  }

  await execute("DELETE FROM roles WHERE id = ?", [roleId]);
  return jsonResponse({ success: true });
}

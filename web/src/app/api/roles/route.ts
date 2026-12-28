import { authenticateRequest } from "@/lib/auth";
import { execute, query } from "@/lib/db";
import { errorResponse, jsonResponse, readJsonBody } from "@/lib/http";
import { PERMISSIONS, hasAnyPermission, hasPermission } from "@/lib/permissions";
import { listRoles } from "@/lib/queries";

type RoleBody = {
  name?: string;
  description?: string;
  permissions?: unknown;
};

export async function GET(request: Request) {
  const actor = await authenticateRequest(request);
  if (!actor) {
    return errorResponse("Authentication required", 401);
  }
  if (!hasAnyPermission(actor, [PERMISSIONS.ROLES_MANAGE, PERMISSIONS.USERS_MANAGE])) {
    return errorResponse("Permission denied", 403);
  }
  return jsonResponse({ success: true, roles: await listRoles() });
}

export async function POST(request: Request) {
  const actor = await authenticateRequest(request);
  if (!actor) {
    return errorResponse("Authentication required", 401);
  }
  if (!hasPermission(actor, PERMISSIONS.ROLES_MANAGE)) {
    return errorResponse("Permission denied", 403);
  }

  const body = await readJsonBody<RoleBody>(request);
  const name = (body?.name ?? "").trim();
  if (!name) return errorResponse("Role name is required", 400);

  const existing = await query<{ id: number }>("SELECT id FROM roles WHERE name = ? LIMIT 1", [name]);
  if (existing.length) return errorResponse("A role with that name already exists", 409);

  const result = await execute("INSERT INTO roles (name, description) VALUES (?, ?)", [
    name,
    (body?.description ?? "").trim() || null,
  ]);
  const roleId = Number(result.insertId);

  const requestedCodes = Array.isArray(body?.permissions)
    ? body!.permissions.filter((code): code is string => typeof code === "string")
    : [];
  if (requestedCodes.length > 0) {
    const permRows = await query<{ id: number; code: string }>("SELECT id, code FROM permissions");
    for (const code of requestedCodes) {
      const perm = permRows.find((p) => p.code === code);
      if (perm) {
        await execute(
          "INSERT IGNORE INTO role_permissions (role_id, permission_id) VALUES (?, ?)",
          [roleId, perm.id],
        );
      }
    }
  }

  const role = (await listRoles()).find((r) => Number(r.id) === roleId) ?? null;
  return jsonResponse({ success: true, role }, 201);
}

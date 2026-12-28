import { authenticateRequest } from "@/lib/auth";
import { errorResponse, jsonResponse } from "@/lib/http";
import { PERMISSIONS, hasAnyPermission } from "@/lib/permissions";
import { listPermissions } from "@/lib/queries";

export async function GET(request: Request) {
  const actor = await authenticateRequest(request);
  if (!actor) {
    return errorResponse("Authentication required", 401);
  }
  if (!hasAnyPermission(actor, [PERMISSIONS.ROLES_MANAGE, PERMISSIONS.USERS_MANAGE])) {
    return errorResponse("Permission denied", 403);
  }
  return jsonResponse({ success: true, permissions: await listPermissions() });
}

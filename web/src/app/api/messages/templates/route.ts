import { authenticateRequest } from "@/lib/auth";
import { getMessageTemplates } from "@/lib/devices";
import { errorResponse, jsonResponse } from "@/lib/http";
import { PERMISSIONS, hasAnyPermission } from "@/lib/permissions";

export async function GET(request: Request) {
  const actor = await authenticateRequest(request);
  if (!actor) {
    return errorResponse("Authentication required", 401);
  }
  if (!hasAnyPermission(actor, [PERMISSIONS.DEVICES_READ, PERMISSIONS.MESSAGES_SEND])) {
    return errorResponse("Permission denied", 403);
  }
  return jsonResponse({ success: true, templates: await getMessageTemplates() });
}

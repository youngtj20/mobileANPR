import { authenticateRequest } from "@/lib/auth";
import { listDeviceMessages } from "@/lib/devices";
import { errorResponse, intParam, jsonResponse } from "@/lib/http";
import { PERMISSIONS, hasAnyPermission } from "@/lib/permissions";

export async function GET(request: Request) {
  const actor = await authenticateRequest(request);
  if (!actor) {
    return errorResponse("Authentication required", 401);
  }
  if (!hasAnyPermission(actor, [PERMISSIONS.DEVICES_READ, PERMISSIONS.MESSAGES_SEND])) {
    return errorResponse("Permission denied", 403);
  }

  const sp = new URL(request.url).searchParams;
  const result = await listDeviceMessages({
    deviceId: sp.get("deviceId") ?? undefined,
    category: sp.get("category") ?? undefined,
    page: intParam(sp.get("page"), 1),
    pageSize: intParam(sp.get("pageSize"), 25),
  });

  return jsonResponse({ success: true, ...result });
}

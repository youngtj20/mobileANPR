import { authenticateRequest } from "@/lib/auth";
import { listDevices } from "@/lib/devices";
import { errorResponse, intParam, jsonResponse } from "@/lib/http";
import { PERMISSIONS, hasPermission } from "@/lib/permissions";

export async function GET(request: Request) {
  const actor = await authenticateRequest(request);
  if (!actor) {
    return errorResponse("Authentication required", 401);
  }
  if (!hasPermission(actor, PERMISSIONS.DEVICES_READ)) {
    return errorResponse("Permission denied", 403);
  }

  const sp = new URL(request.url).searchParams;
  const result = await listDevices({
    search: sp.get("search") ?? sp.get("q") ?? undefined,
    status: sp.get("status") ?? undefined,
    page: intParam(sp.get("page"), 1),
    pageSize: intParam(sp.get("pageSize"), 25),
  });

  return jsonResponse({ success: true, ...result });
}

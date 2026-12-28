import { authenticateRequest } from "@/lib/auth";
import { errorResponse, intParam, jsonResponse } from "@/lib/http";
import { PERMISSIONS, hasPermission } from "@/lib/permissions";
import { listVehicles } from "@/lib/queries";

export async function GET(request: Request) {
  const user = await authenticateRequest(request);
  if (!user) {
    return errorResponse("Authentication required", 401);
  }
  if (!hasPermission(user, PERMISSIONS.VEHICLES_READ)) {
    return errorResponse("Permission denied", 403);
  }

  const sp = new URL(request.url).searchParams;
  const result = await listVehicles({
    plate: sp.get("plate") ?? undefined,
    documentStatus: sp.get("documentStatus") ?? sp.get("status") ?? undefined,
    dueRenewal: sp.get("dueRenewal") ?? undefined,
    page: intParam(sp.get("page"), 1),
    pageSize: intParam(sp.get("pageSize"), 25),
  });

  return jsonResponse({ success: true, ...result });
}

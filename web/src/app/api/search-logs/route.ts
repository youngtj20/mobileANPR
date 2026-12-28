import { authenticateRequest } from "@/lib/auth";
import { errorResponse, intParam, jsonResponse } from "@/lib/http";
import { PERMISSIONS, hasPermission } from "@/lib/permissions";
import { listSearchLogs } from "@/lib/queries";

export async function GET(request: Request) {
  const user = await authenticateRequest(request);
  if (!user) {
    return errorResponse("Authentication required", 401);
  }
  if (!hasPermission(user, PERMISSIONS.SEARCH_LOGS_READ)) {
    return errorResponse("Permission denied", 403);
  }

  const sp = new URL(request.url).searchParams;
  const result = await listSearchLogs({
    username: sp.get("user") ?? sp.get("username") ?? undefined,
    plate: sp.get("plate") ?? undefined,
    status: sp.get("status") ?? undefined,
    from: sp.get("from") ?? undefined,
    to: sp.get("to") ?? undefined,
    page: intParam(sp.get("page"), 1),
    pageSize: intParam(sp.get("pageSize"), 25),
  });

  return jsonResponse({ success: true, ...result });
}

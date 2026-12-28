import { authenticateRequest } from "@/lib/auth";
import { errorResponse, jsonResponse } from "@/lib/http";

export async function GET(request: Request) {
  const user = await authenticateRequest(request);
  if (!user) {
    return errorResponse("Authentication required", 401);
  }
  return jsonResponse({ success: true, user });
}

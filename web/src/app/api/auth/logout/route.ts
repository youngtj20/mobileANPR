import { REFRESH_COOKIE, clearAuthCookies, readCookieHeader, revokeRefreshToken } from "@/lib/auth";
import { jsonResponse, readJsonBody } from "@/lib/http";

export async function POST(request: Request) {
  const body = await readJsonBody<{ refreshToken?: string }>(request);
  const token = body?.refreshToken || readCookieHeader(request, REFRESH_COOKIE);
  if (token) {
    await revokeRefreshToken(token);
  }
  await clearAuthCookies();
  return jsonResponse({ success: true });
}

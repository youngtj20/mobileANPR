import {
  ACCESS_TTL_SECONDS,
  REFRESH_COOKIE,
  consumeRefreshToken,
  createRefreshToken,
  loadSessionUser,
  readCookieHeader,
  setAuthCookies,
  signAccessToken,
} from "@/lib/auth";
import { clientIp, errorResponse, jsonResponse, readJsonBody } from "@/lib/http";

type RefreshBody = {
  refreshToken?: string;
  deviceId?: string;
  deviceName?: string;
};

export async function POST(request: Request) {
  const body = await readJsonBody<RefreshBody>(request);
  const token = body?.refreshToken || readCookieHeader(request, REFRESH_COOKIE);
  if (!token) {
    return errorResponse("Refresh token is required", 401);
  }

  const consumed = await consumeRefreshToken(token);
  if (!consumed) {
    return errorResponse("Invalid or expired refresh token", 401);
  }

  const user = await loadSessionUser(consumed.userId);
  if (!user) {
    return errorResponse("Account is unavailable", 401);
  }

  const accessToken = await signAccessToken({ id: user.id, username: user.username });
  const refresh = await createRefreshToken({
    userId: user.id,
    deviceId: body?.deviceId ?? consumed.deviceId,
    deviceName: body?.deviceName ?? consumed.deviceName,
    userAgent: request.headers.get("user-agent")?.slice(0, 255) ?? null,
    ip: clientIp(request),
  });

  await setAuthCookies(accessToken, refresh.token);

  return jsonResponse({
    success: true,
    accessToken,
    tokenType: "Bearer",
    expiresIn: ACCESS_TTL_SECONDS,
    refreshToken: refresh.token,
    refreshExpiresIn: refresh.expiresIn,
    user,
  });
}

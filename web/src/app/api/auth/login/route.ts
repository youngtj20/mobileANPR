import {
  ACCESS_TTL_SECONDS,
  createRefreshToken,
  loadSessionUser,
  setAuthCookies,
  signAccessToken,
  verifyPassword,
} from "@/lib/auth";
import { execute, query } from "@/lib/db";
import { clientIp, errorResponse, jsonResponse, readJsonBody } from "@/lib/http";

type LoginBody = {
  username?: string;
  password?: string;
  deviceId?: string;
  deviceName?: string;
};

export async function POST(request: Request) {
  const body = await readJsonBody<LoginBody>(request);
  const username = (body?.username ?? "").trim();
  const password = body?.password ?? "";

  if (!username || !password) {
    return errorResponse("Username and password are required", 400);
  }

  const rows = await query<{
    id: number;
    username: string;
    password_hash: string;
    status: "active" | "disabled";
  }>("SELECT id, username, password_hash, status FROM users WHERE username = ? LIMIT 1", [username]);

  const account = rows[0];
  const passwordOk = account ? await verifyPassword(password, account.password_hash) : false;

  if (!account || account.status !== "active" || !passwordOk) {
    return errorResponse("Invalid username or password", 401);
  }

  await execute("UPDATE users SET last_login_at = NOW() WHERE id = ?", [account.id]);

  const user = await loadSessionUser(Number(account.id));
  if (!user) {
    return errorResponse("Invalid username or password", 401);
  }

  const accessToken = await signAccessToken({ id: user.id, username: user.username });
  const refresh = await createRefreshToken({
    userId: user.id,
    deviceId: body?.deviceId ?? null,
    deviceName: body?.deviceName ?? null,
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

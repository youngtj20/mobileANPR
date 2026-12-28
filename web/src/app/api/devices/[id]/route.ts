import { authenticateRequest } from "@/lib/auth";
import { getDeviceDetail, setDeviceStatus } from "@/lib/devices";
import { errorResponse, jsonResponse, readJsonBody } from "@/lib/http";
import { PERMISSIONS, hasPermission } from "@/lib/permissions";

export async function GET(request: Request, { params }: { params: Promise<{ id: string }> }) {
  const actor = await authenticateRequest(request);
  if (!actor) {
    return errorResponse("Authentication required", 401);
  }
  if (!hasPermission(actor, PERMISSIONS.DEVICES_READ)) {
    return errorResponse("Permission denied", 403);
  }

  const { id } = await params;
  const deviceId = Number(id);
  if (!Number.isInteger(deviceId) || deviceId <= 0) {
    return errorResponse("Invalid device id", 400);
  }

  const detail = await getDeviceDetail(deviceId);
  if (!detail) {
    return errorResponse("Device not found", 404);
  }

  return jsonResponse({ success: true, ...detail });
}

type UpdateDeviceBody = {
  status?: string;
  suspendedReason?: string;
};

export async function PATCH(request: Request, { params }: { params: Promise<{ id: string }> }) {
  const actor = await authenticateRequest(request);
  if (!actor) {
    return errorResponse("Authentication required", 401);
  }
  if (!hasPermission(actor, PERMISSIONS.DEVICES_MANAGE)) {
    return errorResponse("Permission denied", 403);
  }

  const { id } = await params;
  const deviceId = Number(id);
  if (!Number.isInteger(deviceId) || deviceId <= 0) {
    return errorResponse("Invalid device id", 400);
  }

  const body = await readJsonBody<UpdateDeviceBody>(request);
  if (!body || (body.status !== "active" && body.status !== "suspended")) {
    return errorResponse("status must be active or suspended", 400);
  }

  const device = await setDeviceStatus(deviceId, body.status, body.suspendedReason ?? null);
  if (!device) {
    return errorResponse("Device not found", 404);
  }

  return jsonResponse({ success: true, device });
}

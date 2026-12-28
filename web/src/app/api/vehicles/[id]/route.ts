import { authenticateRequest } from "@/lib/auth";
import { errorResponse, jsonResponse } from "@/lib/http";
import { PERMISSIONS, hasPermission } from "@/lib/permissions";
import { getVehicleDetail } from "@/lib/queries";

export async function GET(request: Request, { params }: { params: Promise<{ id: string }> }) {
  const user = await authenticateRequest(request);
  if (!user) {
    return errorResponse("Authentication required", 401);
  }
  if (!hasPermission(user, PERMISSIONS.VEHICLES_READ)) {
    return errorResponse("Permission denied", 403);
  }

  const { id } = await params;
  const vehicleId = Number(id);
  if (!Number.isInteger(vehicleId) || vehicleId <= 0) {
    return errorResponse("Invalid vehicle id", 400);
  }

  const detail = await getVehicleDetail(vehicleId);
  if (!detail) {
    return errorResponse("Vehicle not found", 404);
  }

  return jsonResponse({ success: true, ...detail });
}

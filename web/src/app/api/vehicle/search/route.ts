import { clientIp, errorResponse, jsonResponse, readJsonBody } from "@/lib/http";
import { performVehicleSearch } from "@/lib/searchService";

type SearchBody = {
  plate?: string;
  plateNumber?: string;
  registrationNumber?: string;
  deviceId?: string;
  deviceName?: string;
  model?: string;
  osVersion?: string;
  appVersion?: string;
  latitude?: number | string;
  longitude?: number | string;
  locationAccuracy?: number | string;
};

/**
 * Device search endpoint - no user login required. The device identifies itself with
 * deviceId + deviceName; suspended devices are rejected with HTTP 403.
 */
export async function POST(request: Request) {
  const body = await readJsonBody<SearchBody>(request);
  const plate = (body?.plate ?? body?.plateNumber ?? body?.registrationNumber ?? "").trim();
  const deviceId = (body?.deviceId ?? request.headers.get("x-device-id") ?? "").trim();

  if (!plate) {
    return errorResponse("Plate number is required", 400);
  }
  if (deviceId.length < 6) {
    return errorResponse("deviceId is required", 400);
  }

  const deviceName = body?.deviceName ?? request.headers.get("x-device-name") ?? null;

  let result;
  try {
    result = await performVehicleSearch({
      plateRaw: plate,
      deviceId,
      deviceName,
      model: body?.model ?? null,
      osVersion: body?.osVersion ?? null,
      appVersion: body?.appVersion ?? null,
      ip: clientIp(request),
      latitude: body?.latitude ?? null,
      longitude: body?.longitude ?? null,
      locationAccuracy: body?.locationAccuracy ?? null,
    });
  } catch {
    return errorResponse("Invalid device id", 400);
  }

  const statusCode =
    result.status === "suspended"
      ? 403
      : result.status === "error"
        ? result.plate.length < 3
          ? 400
          : 502
        : 200;

  return jsonResponse(result, statusCode);
}

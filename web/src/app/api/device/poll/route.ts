import { getUnreadMessagesForDevice, upsertDevice } from "@/lib/devices";
import { clientIp, errorResponse, jsonResponse, readJsonBody } from "@/lib/http";

type PollBody = {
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
 * Device heartbeat: registers/refreshes the device, returns its status (active/suspended)
 * and any unread messages addressed to it. No user login required.
 */
export async function POST(request: Request) {
  const body = await readJsonBody<PollBody>(request);
  const deviceId = (body?.deviceId ?? "").trim();
  if (deviceId.length < 6) {
    return errorResponse("deviceId is required", 400);
  }

  let device;
  try {
    device = await upsertDevice({
      deviceId,
      deviceName: body?.deviceName ?? null,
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

  const messages = await getUnreadMessagesForDevice(device.device_id);

  return jsonResponse({
    success: true,
    device: {
      deviceId: device.device_id,
      deviceName: device.device_name,
      status: device.status,
      suspendedReason: device.suspended_reason,
    },
    messages: messages.map((message) => ({
      id: Number(message.id),
      category: message.category,
      title: message.title,
      body: message.body,
      createdAt: message.created_at,
    })),
  });
}

import { acknowledgeMessages } from "@/lib/devices";
import { errorResponse, jsonResponse, readJsonBody } from "@/lib/http";

type AckBody = {
  deviceId?: string;
  messageIds?: unknown;
};

export async function POST(request: Request) {
  const body = await readJsonBody<AckBody>(request);
  const deviceId = (body?.deviceId ?? "").trim();
  if (deviceId.length < 6) {
    return errorResponse("deviceId is required", 400);
  }

  const ids = Array.isArray(body?.messageIds)
    ? body!.messageIds
        .map((value) => Number(value))
        .filter((value) => Number.isInteger(value) && value > 0)
    : [];

  const acknowledged = await acknowledgeMessages(deviceId, ids);
  return jsonResponse({ success: true, acknowledged });
}

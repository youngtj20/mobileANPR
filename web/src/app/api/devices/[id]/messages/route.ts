import { authenticateRequest } from "@/lib/auth";
import { getDeviceById, getMessageTemplates, sendDeviceMessage } from "@/lib/devices";
import { errorResponse, jsonResponse, readJsonBody } from "@/lib/http";
import { PERMISSIONS, hasPermission } from "@/lib/permissions";
import type { MessageCategory } from "@/lib/types";

type SendMessageBody = {
  title?: string;
  body?: string;
  category?: string;
  templateKey?: string;
};

export async function POST(request: Request, { params }: { params: Promise<{ id: string }> }) {
  const actor = await authenticateRequest(request);
  if (!actor) {
    return errorResponse("Authentication required", 401);
  }
  if (!hasPermission(actor, PERMISSIONS.MESSAGES_SEND)) {
    return errorResponse("Permission denied", 403);
  }

  const { id } = await params;
  const deviceId = Number(id);
  if (!Number.isInteger(deviceId) || deviceId <= 0) {
    return errorResponse("Invalid device id", 400);
  }

  const device = await getDeviceById(deviceId);
  if (!device) {
    return errorResponse("Device not found", 404);
  }

  const body = await readJsonBody<SendMessageBody>(request);
  if (!body) {
    return errorResponse("Invalid request body", 400);
  }

  let category: MessageCategory = "admin";
  if (body.category === "admin" || body.category === "customer" || body.category === "predefined") {
    category = body.category;
  } else if (body.category) {
    return errorResponse("category must be admin, customer or predefined", 400);
  }

  let title = (body.title ?? "").trim();
  let messageBody = (body.body ?? "").trim();
  let templateKey: string | null = null;

  if (body.templateKey?.trim()) {
    const templates = await getMessageTemplates();
    const template = templates.find((item) => item.template_key === body.templateKey!.trim());
    if (!template) {
      return errorResponse("Unknown message template", 400);
    }
    templateKey = template.template_key;
    if (!title) title = template.title;
    if (!messageBody) messageBody = template.body;
    if (!body.category) category = template.category;
  }

  if (!title) title = "Message from PlateScan";
  if (!messageBody) {
    return errorResponse("Message body is required", 400);
  }

  const message = await sendDeviceMessage({
    device,
    category,
    title,
    body: messageBody,
    templateKey,
    createdBy: actor.id,
  });

  return jsonResponse({ success: true, message }, 201);
}

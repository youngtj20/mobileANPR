import { execute, query } from "./db";
import type {
  DeviceMessageRow,
  DeviceRow,
  MessageCategory,
  MessageTemplateRow,
  SearchLogRow,
} from "./types";

function clampPaging(pageRaw?: number, pageSizeRaw?: number): { page: number; pageSize: number } {
  const page = Number.isFinite(pageRaw) && (pageRaw as number) > 0 ? Math.floor(pageRaw as number) : 1;
  const pageSize =
    Number.isFinite(pageSizeRaw) && (pageSizeRaw as number) > 0
      ? Math.min(100, Math.floor(pageSizeRaw as number))
      : 25;
  return { page, pageSize };
}

export function normalizeDeviceId(value: unknown): string {
  return String(value ?? "").trim().slice(0, 120);
}

export function cleanText(value: unknown, max: number): string | null {
  if (value === null || value === undefined) return null;
  const text = String(value).trim();
  if (!text) return null;
  return text.slice(0, max);
}

export type DeviceUpsertInput = {
  deviceId: string;
  deviceName?: string | null;
  model?: string | null;
  osVersion?: string | null;
  appVersion?: string | null;
  ip?: string | null;
  latitude?: number | string | null;
  longitude?: number | string | null;
  locationAccuracy?: number | string | null;
};

export type DeviceLocation = {
  latitude: number;
  longitude: number;
  accuracy: number | null;
};

/**
 * Validates a device-reported GPS fix. Returns null when either coordinate is missing, not a
 * finite number, or out of range; coordinates are rounded to the DECIMAL(10,7) column precision.
 */
export function normalizeLocation(input: {
  latitude?: number | string | null;
  longitude?: number | string | null;
  locationAccuracy?: number | string | null;
}): DeviceLocation | null {
  if (input.latitude === null || input.latitude === undefined) return null;
  if (input.longitude === null || input.longitude === undefined) return null;
  if (String(input.latitude).trim() === "" || String(input.longitude).trim() === "") return null;

  const latitude = Number(input.latitude);
  const longitude = Number(input.longitude);
  if (!Number.isFinite(latitude) || !Number.isFinite(longitude)) return null;
  if (latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) return null;

  const accuracyRaw = input.locationAccuracy;
  const accuracyNumber =
    accuracyRaw === null || accuracyRaw === undefined || String(accuracyRaw).trim() === ""
      ? Number.NaN
      : Number(accuracyRaw);
  const accuracy = Number.isFinite(accuracyNumber)
    ? Math.min(Math.max(accuracyNumber, 0), 1_000_000)
    : null;

  return {
    latitude: Math.round(latitude * 1e7) / 1e7,
    longitude: Math.round(longitude * 1e7) / 1e7,
    accuracy,
  };
}

/** Registers a device on first contact and refreshes its metadata / last-seen time. */
export async function upsertDevice(input: DeviceUpsertInput): Promise<DeviceRow> {
  const deviceId = normalizeDeviceId(input.deviceId);
  if (deviceId.length < 6) {
    throw new Error("Invalid device id");
  }

  const location = normalizeLocation(input);

  await execute(
    `INSERT INTO devices
       (device_id, device_name, model, os_version, app_version, last_seen_at, last_seen_ip,
        latitude, longitude, location_accuracy_m, location_updated_at)
     VALUES (?, ?, ?, ?, ?, NOW(), ?, ?, ?, ?, IF(? = 1, NOW(), NULL))
     ON DUPLICATE KEY UPDATE
       device_name = COALESCE(VALUES(device_name), device_name),
       model = COALESCE(VALUES(model), model),
       os_version = COALESCE(VALUES(os_version), os_version),
       app_version = COALESCE(VALUES(app_version), app_version),
       last_seen_at = NOW(),
       last_seen_ip = COALESCE(VALUES(last_seen_ip), last_seen_ip),
       latitude = COALESCE(VALUES(latitude), latitude),
       longitude = COALESCE(VALUES(longitude), longitude),
       location_accuracy_m = COALESCE(VALUES(location_accuracy_m), location_accuracy_m),
       location_updated_at = IF(VALUES(latitude) IS NOT NULL, NOW(), location_updated_at),
       updated_at = CURRENT_TIMESTAMP`,
    [
      deviceId,
      cleanText(input.deviceName, 190),
      cleanText(input.model, 190),
      cleanText(input.osVersion, 80),
      cleanText(input.appVersion, 40),
      cleanText(input.ip, 64),
      location?.latitude ?? null,
      location?.longitude ?? null,
      location?.accuracy ?? null,
      location ? 1 : null,
    ],
  );

  const rows = await query<DeviceRow>("SELECT * FROM devices WHERE device_id = ? LIMIT 1", [deviceId]);
  return rows[0];
}

export async function getDeviceById(id: number): Promise<DeviceRow | null> {
  const rows = await query<DeviceRow>("SELECT * FROM devices WHERE id = ? LIMIT 1", [id]);
  return rows[0] ?? null;
}

export type DeviceListRow = DeviceRow & {
  search_count: number | string;
  message_count: number | string;
  unread_message_count: number | string;
  last_search_at: string | null;
};

export type DeviceListResult = {
  rows: DeviceListRow[];
  total: number;
  page: number;
  pageSize: number;
  totalPages: number;
};

export async function listDevices(filters: {
  search?: string;
  status?: string;
  page?: number;
  pageSize?: number;
}): Promise<DeviceListResult> {
  const { page, pageSize } = clampPaging(filters.page, filters.pageSize);
  const where: string[] = [];
  const params: unknown[] = [];

  if (filters.search?.trim()) {
    const term = `%${filters.search.trim()}%`;
    where.push("(d.device_name LIKE ? OR d.device_id LIKE ? OR d.model LIKE ?)");
    params.push(term, term, term);
  }
  if (filters.status === "active" || filters.status === "suspended") {
    where.push("d.status = ?");
    params.push(filters.status);
  }

  const whereSql = where.length ? `WHERE ${where.join(" AND ")}` : "";
  const offset = (page - 1) * pageSize;

  const countRows = await query<{ total: number }>(
    `SELECT COUNT(*) AS total FROM devices d ${whereSql}`,
    params,
  );
  const total = Number(countRows[0]?.total ?? 0);

  const rows = await query<DeviceListRow>(
    `SELECT d.*,
       (SELECT COUNT(*) FROM search_logs s WHERE s.device_id = d.device_id) AS search_count,
       (SELECT COUNT(*) FROM device_messages m WHERE m.device_id = d.device_id) AS message_count,
       (SELECT COUNT(*) FROM device_messages m WHERE m.device_id = d.device_id AND m.read_at IS NULL) AS unread_message_count,
       (SELECT MAX(s.searched_at) FROM search_logs s WHERE s.device_id = d.device_id) AS last_search_at
     FROM devices d
     ${whereSql}
     ORDER BY d.last_seen_at IS NULL, d.last_seen_at DESC, d.id DESC
     LIMIT ${pageSize} OFFSET ${offset}`,
    params,
  );

  return { rows, total, page, pageSize, totalPages: Math.max(1, Math.ceil(total / pageSize)) };
}

export type DeviceDetail = {
  device: DeviceRow;
  recentSearches: SearchLogRow[];
  messages: DeviceMessageRow[];
};

export async function getDeviceDetail(id: number): Promise<DeviceDetail | null> {
  const device = await getDeviceById(id);
  if (!device) return null;

  const recentSearches = await query<SearchLogRow>(
    "SELECT * FROM search_logs WHERE device_id = ? ORDER BY searched_at DESC, id DESC LIMIT 25",
    [device.device_id],
  );
  const messages = await query<DeviceMessageRow>(
    "SELECT * FROM device_messages WHERE device_id = ? ORDER BY created_at DESC, id DESC LIMIT 50",
    [device.device_id],
  );

  return { device, recentSearches, messages };
}

export async function setDeviceStatus(
  id: number,
  status: "active" | "suspended",
  reason?: string | null,
): Promise<DeviceRow | null> {
  const existing = await getDeviceById(id);
  if (!existing) return null;

  if (status === "suspended") {
    await execute(
      "UPDATE devices SET status = 'suspended', suspended_at = NOW(), suspended_reason = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?",
      [cleanText(reason, 255), id],
    );
  } else {
    await execute(
      "UPDATE devices SET status = 'active', suspended_at = NULL, suspended_reason = NULL, updated_at = CURRENT_TIMESTAMP WHERE id = ?",
      [id],
    );
  }
  return getDeviceById(id);
}

// ---------------------------------------------------------------------------------------------
// Messages
// ---------------------------------------------------------------------------------------------

export async function sendDeviceMessage(input: {
  device: DeviceRow;
  category: MessageCategory;
  title: string;
  body: string;
  templateKey?: string | null;
  createdBy: number | null;
}): Promise<DeviceMessageRow> {
  const result = await execute(
    `INSERT INTO device_messages (device_id, category, title, body, template_key, created_by)
     VALUES (?, ?, ?, ?, ?, ?)`,
    [
      input.device.device_id,
      input.category,
      input.title.slice(0, 190),
      input.body.slice(0, 1000),
      cleanText(input.templateKey, 80),
      input.createdBy,
    ],
  );
  const rows = await query<DeviceMessageRow>(
    "SELECT * FROM device_messages WHERE id = ? LIMIT 1",
    [Number(result.insertId)],
  );
  return rows[0];
}

/** Returns unread messages for a device and marks them as delivered. */
export async function getUnreadMessagesForDevice(deviceId: string): Promise<DeviceMessageRow[]> {
  const rows = await query<DeviceMessageRow>(
    `SELECT * FROM device_messages
     WHERE device_id = ? AND read_at IS NULL
     ORDER BY created_at ASC, id ASC
     LIMIT 20`,
    [deviceId],
  );
  if (rows.length > 0) {
    const ids = rows.map((row) => Number(row.id));
    const placeholders = ids.map(() => "?").join(", ");
    await execute(
      `UPDATE device_messages SET delivered_at = COALESCE(delivered_at, NOW()) WHERE id IN (${placeholders})`,
      ids,
    );
  }
  return rows;
}

export async function acknowledgeMessages(deviceId: string, messageIds: number[]): Promise<number> {
  const validIds = messageIds.filter((id) => Number.isInteger(id) && id > 0);
  if (validIds.length === 0) return 0;
  const placeholders = validIds.map(() => "?").join(", ");
  const result = await execute(
    `UPDATE device_messages
     SET read_at = NOW(), delivered_at = COALESCE(delivered_at, NOW())
     WHERE device_id = ? AND read_at IS NULL AND id IN (${placeholders})`,
    [deviceId, ...validIds],
  );
  return result.affectedRows ?? 0;
}

export async function getMessageTemplates(): Promise<MessageTemplateRow[]> {
  return query<MessageTemplateRow>(
    "SELECT * FROM message_templates ORDER BY category ASC, title ASC",
  );
}

export type DeviceMessageListRow = DeviceMessageRow & { device_name: string | null };

export type DeviceMessageListResult = {
  rows: DeviceMessageListRow[];
  total: number;
  page: number;
  pageSize: number;
  totalPages: number;
};

export async function listDeviceMessages(filters: {
  deviceId?: string;
  category?: string;
  page?: number;
  pageSize?: number;
}): Promise<DeviceMessageListResult> {
  const { page, pageSize } = clampPaging(filters.page, filters.pageSize);
  const where: string[] = [];
  const params: unknown[] = [];

  if (filters.deviceId?.trim()) {
    where.push("m.device_id = ?");
    params.push(filters.deviceId.trim());
  }
  if (filters.category?.trim()) {
    where.push("m.category = ?");
    params.push(filters.category.trim());
  }

  const whereSql = where.length ? `WHERE ${where.join(" AND ")}` : "";
  const offset = (page - 1) * pageSize;

  const countRows = await query<{ total: number }>(
    `SELECT COUNT(*) AS total FROM device_messages m ${whereSql}`,
    params,
  );
  const total = Number(countRows[0]?.total ?? 0);

  const rows = await query<DeviceMessageListRow>(
    `SELECT m.*, d.device_name
     FROM device_messages m
     LEFT JOIN devices d ON d.device_id = m.device_id
     ${whereSql}
     ORDER BY m.created_at DESC, m.id DESC
     LIMIT ${pageSize} OFFSET ${offset}`,
    params,
  );

  return { rows, total, page, pageSize, totalPages: Math.max(1, Math.ceil(total / pageSize)) };
}

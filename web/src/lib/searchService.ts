import { execute, query } from "./db";
import {
  computeDocumentStatus,
  normalizeDateValue,
  normalizePlate,
  subtractMonthsIso,
} from "./documents";
import { normalizeLocation, upsertDevice } from "./devices";
import { fetchVehicleServices } from "./vehicleApi";
import type { DeviceRow, DocumentStatus } from "./types";

export type SearchResultDocument = {
  id: number;
  documentType: string;
  issueDate: string | null;
  expiryDate: string | null;
  status: DocumentStatus;
  renewalDate: string | null;
  dataSource: string | null;
  durationMonths: number | null;
};

export type VehicleSearchStatus = "success" | "not_found" | "error" | "suspended";

export type VehicleSearchResult = {
  success: boolean;
  status: VehicleSearchStatus;
  plate: string;
  message: string;
  location: string | null;
  vehicle: {
    id: number;
    plateNumber: string;
    status: string;
    lastCheckedAt: string | null;
    make: string | null;
    model: string | null;
    type: string | null;
    colour: string | null;
    chassisNumber: string | null;
    engineNumber: string | null;
  } | null;
  documents: SearchResultDocument[];
  searchLogId: number;
  searchedAt: string | null;
};

function buildSummary(
  status: VehicleSearchStatus,
  message: string,
  services: { serviceName?: string }[],
): string {
  if (status === "success" && services.length > 0) {
    const names = services
      .map((service) => service.serviceName)
      .filter((name): name is string => typeof name === "string" && name.trim().length > 0)
      .join(", ");
    const summary = `${services.length} service${services.length === 1 ? "" : "s"} found${names ? `: ${names}` : ""}`;
    return summary.slice(0, 500);
  }
  return (message || status).slice(0, 500);
}

/**
 * Executes a vehicle search for a device (no user login required), persists the vehicle and
 * its documents in MySQL, and writes an audit row to search_logs for every attempt.
 * Suspended devices are rejected and the attempt is logged.
 */
export async function performVehicleSearch(input: {
  plateRaw: string;
  deviceId: string;
  deviceName?: string | null;
  model?: string | null;
  osVersion?: string | null;
  appVersion?: string | null;
  ip?: string | null;
  latitude?: number | string | null;
  longitude?: number | string | null;
  locationAccuracy?: number | string | null;
}): Promise<VehicleSearchResult> {
  const plate = normalizePlate(input.plateRaw);
  const deviceLocation = normalizeLocation({
    latitude: input.latitude ?? null,
    longitude: input.longitude ?? null,
    locationAccuracy: input.locationAccuracy ?? null,
  });
  const device = await upsertDevice({
    deviceId: input.deviceId,
    deviceName: input.deviceName ?? null,
    model: input.model ?? null,
    osVersion: input.osVersion ?? null,
    appVersion: input.appVersion ?? null,
    ip: input.ip ?? null,
    latitude: deviceLocation?.latitude ?? null,
    longitude: deviceLocation?.longitude ?? null,
    locationAccuracy: deviceLocation?.accuracy ?? null,
  });

  async function writeLog(
    status: VehicleSearchStatus,
    summary: string,
    vehicleId: number | null,
  ): Promise<{ id: number; searchedAt: string | null }> {
    const result = await execute(
      `INSERT INTO search_logs
         (user_id, username, device_id, device_name, plate_number, searched_at, status, result_summary, vehicle_id,
          latitude, longitude, location_accuracy_m)
       VALUES (NULL, NULL, ?, ?, ?, NOW(), ?, ?, ?, ?, ?, ?)`,
      [
        device.device_id,
        device.device_name,
        plate,
        status,
        summary.slice(0, 500),
        vehicleId,
        deviceLocation?.latitude ?? null,
        deviceLocation?.longitude ?? null,
        deviceLocation?.accuracy ?? null,
      ],
    );
    const id = Number(result.insertId);
    const rows = await query<{ searched_at: string }>(
      "SELECT searched_at FROM search_logs WHERE id = ? LIMIT 1",
      [id],
    );
    return { id, searchedAt: rows[0]?.searched_at ?? null };
  }

  if (device.status === "suspended") {
    const reason = device.suspended_reason
      ? `This device has been suspended: ${device.suspended_reason}`
      : "This device has been suspended. Contact an administrator.";
    const log = await writeLog("suspended", reason, null);
    return {
      success: false,
      status: "suspended",
      plate,
      message: reason,
      location: null,
      vehicle: null,
      documents: [],
      searchLogId: log.id,
      searchedAt: log.searchedAt,
    };
  }

  if (plate.length < 3) {
    const log = await writeLog("error", "Invalid plate number", null);
    return {
      success: false,
      status: "error",
      plate,
      message: "Enter a valid plate number (at least 3 characters).",
      location: null,
      vehicle: null,
      documents: [],
      searchLogId: log.id,
      searchedAt: log.searchedAt,
    };
  }

  const upstream = await fetchVehicleServices(plate);

  let status: VehicleSearchStatus;
  if (upstream.ok) {
    status = "success";
  } else if (upstream.httpStatus === 404 || (upstream.httpStatus >= 200 && upstream.httpStatus < 300)) {
    status = "not_found";
  } else {
    status = "error";
  }

  if (status !== "success") {
    const message =
      status === "not_found"
        ? upstream.message || "Vehicle not found"
        : upstream.message || "Vehicle service request failed";
    const log = await writeLog(status, message, null);
    return {
      success: false,
      status,
      plate,
      message,
      location: null,
      vehicle: null,
      documents: [],
      searchLogId: log.id,
      searchedAt: log.searchedAt,
    };
  }

  // Vehicle identity fields are repeated on each service; take the first non-empty value.
  const pick = (values: unknown[]): string | null => {
    for (const value of values) {
      if (typeof value === "string") {
        const trimmed = value.trim();
        if (trimmed.length > 0 && trimmed.toUpperCase() !== "NA") {
          return trimmed.slice(0, 120);
        }
      }
    }
    return null;
  };
  const vehicleMake = pick(upstream.services.map((service) => service.vehicleMake));
  const vehicleModel = pick(upstream.services.map((service) => service.vehicleModel));
  const vehicleType = pick(upstream.services.map((service) => service.vehicleType));
  const vehicleColour = pick(upstream.services.map((service) => service.vehicleColour));
  const chassisNumber = pick(upstream.services.map((service) => service.chassisNumber));
  const engineNumber = pick(upstream.services.map((service) => service.engineNumber));

  // Persist the vehicle record (owner / registration fields can be filled by admins later).
  const rawPayload = JSON.stringify({
    message: upstream.message,
    services: upstream.services,
  });
  await execute(
    `INSERT INTO vehicles
       (plate_number, vehicle_make, vehicle_model, vehicle_type, vehicle_colour, chassis_number, engine_number, status, raw_payload, last_checked_at)
     VALUES (?, ?, ?, ?, ?, ?, ?, 'active', ?, NOW())
     ON DUPLICATE KEY UPDATE
       vehicle_make = COALESCE(VALUES(vehicle_make), vehicle_make),
       vehicle_model = COALESCE(VALUES(vehicle_model), vehicle_model),
       vehicle_type = COALESCE(VALUES(vehicle_type), vehicle_type),
       vehicle_colour = COALESCE(VALUES(vehicle_colour), vehicle_colour),
       chassis_number = COALESCE(VALUES(chassis_number), chassis_number),
       engine_number = COALESCE(VALUES(engine_number), engine_number),
       raw_payload = VALUES(raw_payload),
       last_checked_at = NOW(),
       updated_at = CURRENT_TIMESTAMP`,
    [plate, vehicleMake, vehicleModel, vehicleType, vehicleColour, chassisNumber, engineNumber, rawPayload],
  );

  const vehicleRows = await query<{
    id: number;
    plate_number: string;
    status: string;
    last_checked_at: string | null;
    vehicle_make: string | null;
    vehicle_model: string | null;
    vehicle_type: string | null;
    vehicle_colour: string | null;
    chassis_number: string | null;
    engine_number: string | null;
  }>(
    `SELECT id, plate_number, status, last_checked_at,
            vehicle_make, vehicle_model, vehicle_type, vehicle_colour, chassis_number, engine_number
     FROM vehicles WHERE plate_number = ? LIMIT 1`,
    [plate],
  );
  const vehicle = vehicleRows[0];

  // Persist each service as a document, deriving issue date and status.
  for (const service of upstream.services) {
    const documentType = (service.serviceName || "").trim().slice(0, 120);
    if (!documentType) continue;

    const expiry = normalizeDateValue(service.expiry);
    const durationNumber = Number(service.durationInMonth);
    const durationMonths = Number.isFinite(durationNumber) ? Math.trunc(durationNumber) : null;
    const issueDate =
      expiry && durationMonths && durationMonths > 0 ? subtractMonthsIso(expiry, durationMonths) : null;
    const renewalDate = expiry;
    const docStatus = computeDocumentStatus(expiry);
    const dataSource = (service.dataSource || "").trim().slice(0, 120) || null;

    await execute(
      `INSERT INTO documents
         (vehicle_id, document_type, issue_date, expiry_date, status, renewal_date, data_source, duration_months)
       VALUES (?, ?, ?, ?, ?, ?, ?, ?)
       ON DUPLICATE KEY UPDATE
         issue_date = VALUES(issue_date),
         expiry_date = VALUES(expiry_date),
         status = VALUES(status),
         renewal_date = VALUES(renewal_date),
         data_source = VALUES(data_source),
         duration_months = VALUES(duration_months),
         updated_at = CURRENT_TIMESTAMP`,
      [vehicle.id, documentType, issueDate, expiry, docStatus, renewalDate, dataSource, durationMonths],
    );
  }

  const docRows = await query<{
    id: number;
    document_type: string;
    issue_date: string | null;
    expiry_date: string | null;
    renewal_date: string | null;
    data_source: string | null;
    duration_months: number | null;
  }>(
    `SELECT id, document_type, issue_date, expiry_date, renewal_date, data_source, duration_months
     FROM documents WHERE vehicle_id = ?
     ORDER BY expiry_date IS NULL, expiry_date ASC, document_type ASC`,
    [vehicle.id],
  );

  const documents: SearchResultDocument[] = docRows.map((row) => ({
    id: Number(row.id),
    documentType: row.document_type,
    issueDate: row.issue_date,
    expiryDate: row.expiry_date,
    status: computeDocumentStatus(row.expiry_date),
    renewalDate: row.renewal_date,
    dataSource: row.data_source,
    durationMonths: row.duration_months === null ? null : Number(row.duration_months),
  }));

  const summary = buildSummary("success", upstream.message, upstream.services);
  const log = await writeLog("success", summary, Number(vehicle.id));

  const locations = Array.from(
    new Set(
      upstream.services
        .map((service) => (typeof service.dataSource === "string" ? service.dataSource.trim() : ""))
        .filter((value) => value.length > 0),
    ),
  );
  const location = locations.length > 0 ? locations.join(", ").slice(0, 190) : null;

  return {
    success: true,
    status: "success",
    plate,
    message: upstream.message || "Services found",
    location,
    vehicle: {
      id: Number(vehicle.id),
      plateNumber: vehicle.plate_number,
      status: vehicle.status,
      lastCheckedAt: vehicle.last_checked_at,
      make: vehicle.vehicle_make,
      model: vehicle.vehicle_model,
      type: vehicle.vehicle_type,
      colour: vehicle.vehicle_colour,
      chassisNumber: vehicle.chassis_number,
      engineNumber: vehicle.engine_number,
    },
    documents,
    searchLogId: log.id,
    searchedAt: log.searchedAt,
  };
}

// Keep the type import used in callers that need the resolved device row.
export type { DeviceRow };

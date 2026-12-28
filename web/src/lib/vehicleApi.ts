export type ExternalService = {
  serviceName?: string;
  serviceCode?: string;
  expiry?: string;
  dataSource?: string;
  durationInMonth?: number;
  vehicleMake?: string;
  vehicleModel?: string;
  vehicleType?: string;
  vehicleColour?: string;
  chassisNumber?: string;
  engineNumber?: string;
};

export type VehicleServicesResult = {
  ok: boolean;
  httpStatus: number;
  services: ExternalService[];
  message: string;
  raw: unknown;
};

/**
 * Calls the external vehicle information service. The Bearer token is read from
 * server-only environment variables and never leaves this process.
 */
export async function fetchVehicleServices(plate: string): Promise<VehicleServicesResult> {
  const base = process.env.VEHICLE_API_BASE_URL;
  const token = process.env.VEHICLE_API_TOKEN;

  if (!base || !token) {
    return {
      ok: false,
      httpStatus: 0,
      services: [],
      message: "Vehicle service is not configured on the server.",
      raw: null,
    };
  }

  const url = `${base.replace(/\/$/, "")}/api/vehicle-services/${encodeURIComponent(plate)}`;

  try {
    const response = await fetch(url, {
      method: "GET",
      headers: {
        Authorization: `Bearer ${token}`,
        Accept: "application/json",
      },
      cache: "no-store",
      signal: AbortSignal.timeout(15000),
    });

    let body: unknown = null;
    try {
      body = await response.json();
    } catch {
      body = null;
    }

    const payload = (body ?? {}) as {
      success?: boolean;
      data?: unknown;
      message?: string;
    };
    const services = Array.isArray(payload.data) ? (payload.data as ExternalService[]) : [];
    const message =
      typeof payload.message === "string" && payload.message.trim()
        ? payload.message
        : response.ok
          ? services.length > 0
            ? `Services found (${services.length})`
            : "No services found"
          : `Vehicle service responded with HTTP ${response.status}`;

    if (!response.ok) {
      return { ok: false, httpStatus: response.status, services: [], message, raw: body };
    }

    return {
      ok: payload.success === true,
      httpStatus: response.status,
      services,
      message,
      raw: body,
    };
  } catch (error) {
    const message = error instanceof Error ? error.message : "Vehicle service request failed";
    return { ok: false, httpStatus: 0, services: [], message, raw: null };
  }
}

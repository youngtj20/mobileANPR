import { query } from "./db";
import { expiringThresholdDays, normalizePlate } from "./documents";
import type {
  DocumentRow,
  DocumentStatus,
  PermissionRow,
  RoleRow,
  SearchLogRow,
  UserListRow,
  VehicleListRow,
  VehicleRow,
} from "./types";

export type Paginated<T> = {
  rows: T[];
  total: number;
  page: number;
  pageSize: number;
  totalPages: number;
};

export type SearchLogFilters = {
  username?: string;
  plate?: string;
  status?: string;
  from?: string;
  to?: string;
  page?: number;
  pageSize?: number;
};

export type VehicleFilters = {
  plate?: string;
  documentStatus?: string;
  dueRenewal?: string;
  page?: number;
  pageSize?: number;
};

function clampPagination(pageRaw?: number, pageSizeRaw?: number): { page: number; pageSize: number } {
  const page = Number.isFinite(pageRaw) && (pageRaw as number) > 0 ? Math.floor(pageRaw as number) : 1;
  const pageSize =
    Number.isFinite(pageSizeRaw) && (pageSizeRaw as number) > 0
      ? Math.min(100, Math.floor(pageSizeRaw as number))
      : 25;
  return { page, pageSize };
}

function buildSearchLogWhere(filters: SearchLogFilters): { whereSql: string; params: unknown[] } {
  const where: string[] = [];
  const params: unknown[] = [];

  if (filters.username?.trim()) {
    const term = `%${filters.username.trim()}%`;
    where.push("(l.username LIKE ? OR l.device_name LIKE ? OR l.device_id LIKE ?)");
    params.push(term, term, term);
  }
  if (filters.plate?.trim()) {
    const normalized = normalizePlate(filters.plate) || filters.plate.trim().toUpperCase();
    where.push("l.plate_number LIKE ?");
    params.push(`%${normalized}%`);
  }
  if (filters.status?.trim()) {
    where.push("l.status = ?");
    params.push(filters.status.trim());
  }
  if (filters.from?.trim()) {
    where.push("l.searched_at >= ?");
    params.push(`${filters.from.trim()} 00:00:00`);
  }
  if (filters.to?.trim()) {
    where.push("l.searched_at <= ?");
    params.push(`${filters.to.trim()} 23:59:59`);
  }

  return { whereSql: where.length ? `WHERE ${where.join(" AND ")}` : "", params };
}

function buildVehicleWhere(filters: VehicleFilters): { whereSql: string; params: unknown[] } {
  const threshold = expiringThresholdDays();
  const where: string[] = [];
  const params: unknown[] = [];

  if (filters.plate?.trim()) {
    const normalized = normalizePlate(filters.plate) || filters.plate.trim().toUpperCase();
    where.push("v.plate_number LIKE ?");
    params.push(`%${normalized}%`);
  }

  const docStatus = filters.documentStatus?.trim();
  if (docStatus === "expired") {
    where.push(
      "EXISTS (SELECT 1 FROM documents d WHERE d.vehicle_id = v.id AND d.expiry_date IS NOT NULL AND d.expiry_date < CURDATE())",
    );
  } else if (docStatus === "expiring_soon") {
    where.push(
      "EXISTS (SELECT 1 FROM documents d WHERE d.vehicle_id = v.id AND d.expiry_date IS NOT NULL AND d.expiry_date >= CURDATE() AND d.expiry_date <= DATE_ADD(CURDATE(), INTERVAL ? DAY))",
    );
    params.push(threshold);
  } else if (docStatus === "valid") {
    where.push(
      "EXISTS (SELECT 1 FROM documents d WHERE d.vehicle_id = v.id AND (d.expiry_date IS NULL OR d.expiry_date > DATE_ADD(CURDATE(), INTERVAL ? DAY)))",
    );
    params.push(threshold);
  }

  const dueRenewal = filters.dueRenewal?.trim();
  if (dueRenewal === "this_month") {
    where.push(
      "EXISTS (SELECT 1 FROM documents d WHERE d.vehicle_id = v.id AND d.expiry_date IS NOT NULL AND YEAR(d.expiry_date) = YEAR(CURDATE()) AND MONTH(d.expiry_date) = MONTH(CURDATE()))",
    );
  } else if (dueRenewal === "next_30_days") {
    where.push(
      "EXISTS (SELECT 1 FROM documents d WHERE d.vehicle_id = v.id AND d.expiry_date IS NOT NULL AND d.expiry_date >= CURDATE() AND d.expiry_date <= DATE_ADD(CURDATE(), INTERVAL ? DAY))",
    );
    params.push(threshold);
  }

  return { whereSql: where.length ? `WHERE ${where.join(" AND ")}` : "", params };
}

// ---------------------------------------------------------------------------------------------
// Search logs
// ---------------------------------------------------------------------------------------------

export async function listSearchLogs(filters: SearchLogFilters): Promise<Paginated<SearchLogRow>> {
  const { page, pageSize } = clampPagination(filters.page, filters.pageSize);
  const { whereSql, params } = buildSearchLogWhere(filters);
  const offset = (page - 1) * pageSize;

  const countRows = await query<{ total: number }>(
    `SELECT COUNT(*) AS total FROM search_logs l ${whereSql}`,
    params,
  );
  const total = Number(countRows[0]?.total ?? 0);

  const rows = await query<SearchLogRow>(
    `SELECT l.*, v.vehicle_type AS vehicle_type
     FROM search_logs l
     LEFT JOIN vehicles v ON v.id = l.vehicle_id
     ${whereSql}
     ORDER BY l.searched_at DESC, l.id DESC
     LIMIT ${pageSize} OFFSET ${offset}`,
    params,
  );

  return { rows, total, page, pageSize, totalPages: Math.max(1, Math.ceil(total / pageSize)) };
}

export async function exportSearchLogs(filters: SearchLogFilters, limit = 50000): Promise<SearchLogRow[]> {
  const { whereSql, params } = buildSearchLogWhere(filters);
  return query<SearchLogRow>(
    `SELECT l.*, v.vehicle_type AS vehicle_type
     FROM search_logs l
     LEFT JOIN vehicles v ON v.id = l.vehicle_id
     ${whereSql}
     ORDER BY l.searched_at DESC, l.id DESC
     LIMIT ${Math.floor(limit)}`,
    params,
  );
}

export async function recentSearchLogs(limit = 8): Promise<SearchLogRow[]> {
  const safeLimit = Math.max(1, Math.min(100, Math.floor(limit)));
  return query<SearchLogRow>(
    `SELECT l.*, v.vehicle_type AS vehicle_type
     FROM search_logs l
     LEFT JOIN vehicles v ON v.id = l.vehicle_id
     ORDER BY l.searched_at DESC, l.id DESC
     LIMIT ${safeLimit}`,
  );
}

// ---------------------------------------------------------------------------------------------
// Vehicles & documents
// ---------------------------------------------------------------------------------------------

export async function listVehicles(filters: VehicleFilters): Promise<Paginated<VehicleListRow>> {
  const { page, pageSize } = clampPagination(filters.page, filters.pageSize);
  const threshold = expiringThresholdDays();
  const { whereSql, params: whereParams } = buildVehicleWhere(filters);
  const offset = (page - 1) * pageSize;

  const countRows = await query<{ total: number }>(
    `SELECT COUNT(*) AS total FROM vehicles v ${whereSql}`,
    whereParams,
  );
  const total = Number(countRows[0]?.total ?? 0);

  const rows = await query<VehicleListRow>(
    `SELECT v.*,
        (SELECT COUNT(*) FROM documents d WHERE d.vehicle_id = v.id) AS document_count,
        (SELECT COUNT(*) FROM documents d WHERE d.vehicle_id = v.id AND (d.expiry_date IS NULL OR d.expiry_date > DATE_ADD(CURDATE(), INTERVAL ? DAY))) AS valid_count,
        (SELECT COUNT(*) FROM documents d WHERE d.vehicle_id = v.id AND d.expiry_date IS NOT NULL AND d.expiry_date >= CURDATE() AND d.expiry_date <= DATE_ADD(CURDATE(), INTERVAL ? DAY)) AS expiring_soon_count,
        (SELECT COUNT(*) FROM documents d WHERE d.vehicle_id = v.id AND d.expiry_date IS NOT NULL AND d.expiry_date < CURDATE()) AS expired_count
     FROM vehicles v
     ${whereSql}
     ORDER BY v.last_checked_at DESC, v.id DESC
     LIMIT ${pageSize} OFFSET ${offset}`,
    [threshold, threshold, ...whereParams],
  );

  return { rows, total, page, pageSize, totalPages: Math.max(1, Math.ceil(total / pageSize)) };
}

export async function exportVehicles(filters: VehicleFilters, limit = 50000): Promise<VehicleListRow[]> {
  const threshold = expiringThresholdDays();
  const { whereSql, params } = buildVehicleWhere(filters);
  return query<VehicleListRow>(
    `SELECT v.*,
        (SELECT COUNT(*) FROM documents d WHERE d.vehicle_id = v.id) AS document_count,
        (SELECT COUNT(*) FROM documents d WHERE d.vehicle_id = v.id AND (d.expiry_date IS NULL OR d.expiry_date > DATE_ADD(CURDATE(), INTERVAL ? DAY))) AS valid_count,
        (SELECT COUNT(*) FROM documents d WHERE d.vehicle_id = v.id AND d.expiry_date IS NOT NULL AND d.expiry_date >= CURDATE() AND d.expiry_date <= DATE_ADD(CURDATE(), INTERVAL ? DAY)) AS expiring_soon_count,
        (SELECT COUNT(*) FROM documents d WHERE d.vehicle_id = v.id AND d.expiry_date IS NOT NULL AND d.expiry_date < CURDATE()) AS expired_count
     FROM vehicles v
     ${whereSql}
     ORDER BY v.last_checked_at DESC, v.id DESC
     LIMIT ${Math.floor(limit)}`,
    [threshold, threshold, ...params],
  );
}

export type VehicleDetail = {
  vehicle: VehicleRow;
  documents: (DocumentRow & { computed_status: DocumentStatus })[];
  recentSearches: SearchLogRow[];
};

export async function getVehicleDetail(id: number): Promise<VehicleDetail | null> {
  const threshold = expiringThresholdDays();
  const vehicleRows = await query<VehicleRow>("SELECT * FROM vehicles WHERE id = ? LIMIT 1", [id]);
  const vehicle = vehicleRows[0];
  if (!vehicle) return null;

  const documents = await query<DocumentRow & { computed_status: DocumentStatus }>(
    `SELECT d.*,
       CASE
         WHEN d.expiry_date IS NULL THEN 'valid'
         WHEN d.expiry_date < CURDATE() THEN 'expired'
         WHEN d.expiry_date <= DATE_ADD(CURDATE(), INTERVAL ? DAY) THEN 'expiring_soon'
         ELSE 'valid'
       END AS computed_status
     FROM documents d
     WHERE d.vehicle_id = ?
     ORDER BY d.expiry_date IS NULL, d.expiry_date ASC, d.document_type ASC`,
    [threshold, id],
  );

  const recentSearches = await query<SearchLogRow>(
    "SELECT * FROM search_logs WHERE vehicle_id = ? ORDER BY searched_at DESC, id DESC LIMIT 20",
    [id],
  );

  return { vehicle, documents, recentSearches };
}

export type DocumentExportRow = {
  plate_number: string;
  owner_name: string | null;
  document_type: string;
  issue_date: string | null;
  expiry_date: string | null;
  renewal_date: string | null;
  data_source: string | null;
  computed_status: DocumentStatus;
};

export async function exportDocuments(options: {
  status?: "expired" | "expiring_soon";
  dueRenewal?: "this_month" | "next_30_days";
  limit?: number;
}): Promise<DocumentExportRow[]> {
  const threshold = expiringThresholdDays();
  const where: string[] = [];
  const params: unknown[] = [];

  if (options.status === "expired") {
    where.push("d.expiry_date IS NOT NULL AND d.expiry_date < CURDATE()");
  } else if (options.status === "expiring_soon") {
    where.push(
      "d.expiry_date IS NOT NULL AND d.expiry_date >= CURDATE() AND d.expiry_date <= DATE_ADD(CURDATE(), INTERVAL ? DAY)",
    );
    params.push(threshold);
  }

  if (options.dueRenewal === "this_month") {
    where.push(
      "d.expiry_date IS NOT NULL AND YEAR(d.expiry_date) = YEAR(CURDATE()) AND MONTH(d.expiry_date) = MONTH(CURDATE())",
    );
  } else if (options.dueRenewal === "next_30_days") {
    where.push(
      "d.expiry_date IS NOT NULL AND d.expiry_date >= CURDATE() AND d.expiry_date <= DATE_ADD(CURDATE(), INTERVAL ? DAY)",
    );
    params.push(threshold);
  }

  const whereSql = where.length ? `WHERE ${where.join(" AND ")}` : "";
  return query<DocumentExportRow>(
    `SELECT v.plate_number, v.owner_name, d.document_type, d.issue_date, d.expiry_date, d.renewal_date, d.data_source,
       CASE
         WHEN d.expiry_date IS NULL THEN 'valid'
         WHEN d.expiry_date < CURDATE() THEN 'expired'
         WHEN d.expiry_date <= DATE_ADD(CURDATE(), INTERVAL ? DAY) THEN 'expiring_soon'
         ELSE 'valid'
       END AS computed_status
     FROM documents d
     JOIN vehicles v ON v.id = d.vehicle_id
     ${whereSql}
     ORDER BY d.expiry_date ASC, v.plate_number ASC
     LIMIT ${Math.max(1, Math.min(100000, Math.floor(options.limit ?? 50000)))}`,
    [threshold, ...params],
  );
}

// ---------------------------------------------------------------------------------------------
// Overview
// ---------------------------------------------------------------------------------------------

export type OverviewStats = {
  totalSearches: number;
  searchesToday: number;
  successfulSearches: number;
  notFoundSearches: number;
  errorSearches: number;
  totalVehicles: number;
  totalDocuments: number;
  validDocuments: number;
  expiringSoonDocuments: number;
  expiredDocuments: number;
  renewalsThisMonth: number;
  totalDevices: number;
  suspendedDevices: number;
  totalMessages: number;
};

export async function getOverviewStats(): Promise<OverviewStats> {
  const threshold = expiringThresholdDays();

  const searchRows = await query<{
    total: number;
    today: number;
    success: number;
    not_found: number;
    error: number;
  }>(
    `SELECT
       COUNT(*) AS total,
       COALESCE(SUM(CASE WHEN DATE(searched_at) = CURDATE() THEN 1 ELSE 0 END), 0) AS today,
       COALESCE(SUM(CASE WHEN status = 'success' THEN 1 ELSE 0 END), 0) AS success,
       COALESCE(SUM(CASE WHEN status = 'not_found' THEN 1 ELSE 0 END), 0) AS not_found,
       COALESCE(SUM(CASE WHEN status = 'error' THEN 1 ELSE 0 END), 0) AS error
     FROM search_logs`,
  );

  const vehicleRows = await query<{ total: number }>("SELECT COUNT(*) AS total FROM vehicles");

  const docRows = await query<{
    total: number;
    valid: number;
    expiring: number;
    expired: number;
    renewals: number;
  }>(
    `SELECT
       COUNT(*) AS total,
       COALESCE(SUM(CASE WHEN expiry_date IS NULL OR expiry_date > DATE_ADD(CURDATE(), INTERVAL ? DAY) THEN 1 ELSE 0 END), 0) AS valid,
       COALESCE(SUM(CASE WHEN expiry_date IS NOT NULL AND expiry_date >= CURDATE() AND expiry_date <= DATE_ADD(CURDATE(), INTERVAL ? DAY) THEN 1 ELSE 0 END), 0) AS expiring,
       COALESCE(SUM(CASE WHEN expiry_date IS NOT NULL AND expiry_date < CURDATE() THEN 1 ELSE 0 END), 0) AS expired,
       COALESCE(SUM(CASE WHEN expiry_date IS NOT NULL AND YEAR(expiry_date) = YEAR(CURDATE()) AND MONTH(expiry_date) = MONTH(CURDATE()) THEN 1 ELSE 0 END), 0) AS renewals
     FROM documents`,
    [threshold, threshold],
  );

  const deviceRows = await query<{ total: number; suspended: number }>(
    `SELECT COUNT(*) AS total,
       COALESCE(SUM(CASE WHEN status = 'suspended' THEN 1 ELSE 0 END), 0) AS suspended
     FROM devices`,
  );
  const messageRows = await query<{ total: number }>("SELECT COUNT(*) AS total FROM device_messages");

  const s = searchRows[0];
  const v = vehicleRows[0];
  const d = docRows[0];
  const dv = deviceRows[0];

  return {
    totalSearches: Number(s?.total ?? 0),
    searchesToday: Number(s?.today ?? 0),
    successfulSearches: Number(s?.success ?? 0),
    notFoundSearches: Number(s?.not_found ?? 0),
    errorSearches: Number(s?.error ?? 0),
    totalVehicles: Number(v?.total ?? 0),
    totalDocuments: Number(d?.total ?? 0),
    validDocuments: Number(d?.valid ?? 0),
    expiringSoonDocuments: Number(d?.expiring ?? 0),
    expiredDocuments: Number(d?.expired ?? 0),
    renewalsThisMonth: Number(d?.renewals ?? 0),
    totalDevices: Number(dv?.total ?? 0),
    suspendedDevices: Number(dv?.suspended ?? 0),
    totalMessages: Number(messageRows[0]?.total ?? 0),
  };
}

// ---------------------------------------------------------------------------------------------
// Users, roles & permissions
// ---------------------------------------------------------------------------------------------

export async function listUsers(): Promise<UserListRow[]> {
  return query<UserListRow>(
    `SELECT u.id, u.username, u.email, u.full_name, u.role_id, r.name AS role_name, u.status,
            u.last_login_at, u.created_at
     FROM users u JOIN roles r ON r.id = u.role_id
     ORDER BY u.created_at ASC, u.id ASC`,
  );
}

export async function listRoles(): Promise<RoleRow[]> {
  const roles = await query<{
    id: number;
    name: string;
    description: string | null;
    created_at: string;
    user_count: number;
  }>(
    `SELECT r.id, r.name, r.description, r.created_at,
            (SELECT COUNT(*) FROM users u WHERE u.role_id = r.id) AS user_count
     FROM roles r ORDER BY r.id ASC`,
  );

  const mappings = await query<{ role_id: number; code: string }>(
    `SELECT rp.role_id, p.code
     FROM role_permissions rp JOIN permissions p ON p.id = rp.permission_id
     ORDER BY p.code ASC`,
  );

  return roles.map((role) => ({
    id: Number(role.id),
    name: role.name,
    description: role.description,
    created_at: role.created_at,
    user_count: Number(role.user_count),
    permissions: mappings
      .filter((m) => Number(m.role_id) === Number(role.id))
      .map((m) => m.code),
  }));
}

export async function listPermissions(): Promise<PermissionRow[]> {
  return query<PermissionRow>("SELECT id, code, description FROM permissions ORDER BY code ASC");
}

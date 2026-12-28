export type DocumentStatus = "valid" | "expired" | "expiring_soon";

export type SessionUser = {
  id: number;
  username: string;
  fullName: string | null;
  email: string | null;
  roleId: number;
  roleName: string;
  permissions: string[];
};

export type UserListRow = {
  id: number;
  username: string;
  email: string | null;
  full_name: string | null;
  role_id: number;
  role_name: string;
  status: "active" | "disabled";
  last_login_at: string | null;
  created_at: string;
};

export type VehicleRow = {
  id: number;
  plate_number: string;
  vehicle_make: string | null;
  vehicle_model: string | null;
  vehicle_type: string | null;
  vehicle_colour: string | null;
  chassis_number: string | null;
  engine_number: string | null;
  owner_name: string | null;
  owner_contact: string | null;
  owner_address: string | null;
  registration_date: string | null;
  status: string;
  last_checked_at: string | null;
  created_at: string;
  updated_at: string;
};

export type VehicleListRow = VehicleRow & {
  document_count: number;
  valid_count: number;
  expiring_soon_count: number;
  expired_count: number;
};

export type DocumentRow = {
  id: number;
  vehicle_id: number;
  document_type: string;
  issue_date: string | null;
  expiry_date: string | null;
  status: DocumentStatus;
  renewal_date: string | null;
  data_source: string | null;
  duration_months: number | null;
  created_at: string;
  updated_at: string;
};

export type SearchLogRow = {
  id: number;
  user_id: number | null;
  username: string | null;
  device_id: string | null;
  device_name: string | null;
  plate_number: string;
  searched_at: string;
  status: string;
  result_summary: string | null;
  vehicle_id: number | null;
  vehicle_type?: string | null;
  latitude?: number | string | null;
  longitude?: number | string | null;
  location_accuracy_m?: number | string | null;
};

export type RoleRow = {
  id: number;
  name: string;
  description: string | null;
  created_at: string;
  permissions: string[];
  user_count?: number;
};

export type PermissionRow = {
  id: number;
  code: string;
  description: string | null;
};

export type DeviceRow = {
  id: number;
  device_id: string;
  device_name: string | null;
  model: string | null;
  os_version: string | null;
  app_version: string | null;
  status: "active" | "suspended";
  suspended_at: string | null;
  suspended_reason: string | null;
  last_seen_at: string | null;
  last_seen_ip: string | null;
  latitude: number | string | null;
  longitude: number | string | null;
  location_accuracy_m: number | string | null;
  location_updated_at: string | null;
  created_at: string;
  updated_at: string;
};

export type MessageCategory = "admin" | "customer" | "predefined";

export type DeviceMessageRow = {
  id: number;
  device_id: string;
  category: MessageCategory;
  title: string;
  body: string;
  template_key: string | null;
  created_by: number | null;
  created_at: string;
  delivered_at: string | null;
  read_at: string | null;
};

export type MessageTemplateRow = {
  id: number;
  template_key: string;
  category: MessageCategory;
  title: string;
  body: string;
  created_at: string;
};

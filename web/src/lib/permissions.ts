export const PERMISSIONS = {
  DASHBOARD_VIEW: "dashboard.view",
  VEHICLE_SEARCH: "vehicle.search",
  SEARCH_LOGS_READ: "search_logs.read",
  VEHICLES_READ: "vehicles.read",
  VEHICLES_MANAGE: "vehicles.manage",
  DEVICES_READ: "devices.read",
  DEVICES_MANAGE: "devices.manage",
  MESSAGES_SEND: "messages.send",
  USERS_MANAGE: "users.manage",
  ROLES_MANAGE: "roles.manage",
  REPORTS_EXPORT: "reports.export",
} as const;

export type PermissionCode = (typeof PERMISSIONS)[keyof typeof PERMISSIONS];

export function hasPermission(user: { permissions: string[] }, code: string): boolean {
  return user.permissions.includes(code);
}

export function hasAnyPermission(user: { permissions: string[] }, codes: string[]): boolean {
  return codes.some((code) => user.permissions.includes(code));
}

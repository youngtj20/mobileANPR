export function formatDateTime(value: string | null | undefined): string {
  if (!value) return "—";
  const text = String(value);
  return text.length >= 16 ? text.slice(0, 16) : text;
}

export function formatDate(value: string | null | undefined): string {
  if (!value) return "—";
  return String(value).slice(0, 10);
}

export function statusBadgeClass(status: string): string {
  switch (status) {
    case "valid":
      return "badge badge-green";
    case "expiring_soon":
      return "badge badge-amber";
    case "expired":
      return "badge badge-red";
    case "success":
      return "badge badge-green";
    case "not_found":
      return "badge badge-amber";
    case "error":
      return "badge badge-red";
    case "active":
      return "badge badge-green";
    case "disabled":
      return "badge badge-muted";
    case "suspended":
      return "badge badge-red";
    default:
      return "badge badge-muted";
  }
}

export function searchStatusLabel(status: string): string {
  switch (status) {
    case "success":
      return "Found";
    case "not_found":
      return "Not found";
    case "error":
      return "Error";
    case "suspended":
      return "Suspended";
    default:
      return status;
  }
}

export function vehicleTypeClass(type: string | null | undefined): string {
  const normalized = (type || "").toLowerCase();
  if (normalized.includes("private")) return "private";
  if (normalized.includes("commercial")) return "commercial";
  return "";
}

export function messageCategoryLabel(category: string): string {
  switch (category) {
    case "admin":
      return "Admin";
    case "customer":
      return "Customer";
    case "predefined":
      return "Predefined";
    default:
      return category;
  }
}

export function messageCategoryBadgeClass(category: string): string {
  switch (category) {
    case "admin":
      return "badge badge-amber";
    case "customer":
      return "badge badge-blue";
    case "predefined":
      return "badge badge-green";
    default:
      return "badge badge-muted";
  }
}

export function documentStatusLabel(status: string): string {
  switch (status) {
    case "valid":
      return "Valid";
    case "expiring_soon":
      return "Expiring soon";
    case "expired":
      return "Expired";
    default:
      return status;
  }
}

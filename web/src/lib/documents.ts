import type { DocumentStatus } from "./types";

export function expiringThresholdDays(): number {
  const value = Number(process.env.EXPIRING_SOON_DAYS || 30);
  return Number.isFinite(value) && value >= 0 ? Math.floor(value) : 30;
}

export function todayIsoDate(): string {
  const now = new Date();
  const year = now.getFullYear();
  const month = String(now.getMonth() + 1).padStart(2, "0");
  const day = String(now.getDate()).padStart(2, "0");
  return `${year}-${month}-${day}`;
}

export function normalizeDateValue(value: unknown): string | null {
  if (value === null || value === undefined) return null;
  const text = String(value).trim();
  if (!text) return null;
  const match = /^(\d{4}-\d{2}-\d{2})/.exec(text);
  return match ? match[1] : null;
}

export function addDaysIso(dateStr: string, days: number): string {
  const [year, month, day] = dateStr.split("-").map(Number);
  const date = new Date(Date.UTC(year, month - 1, day));
  date.setUTCDate(date.getUTCDate() + days);
  return date.toISOString().slice(0, 10);
}

export function subtractMonthsIso(dateStr: string, months: number): string | null {
  const normalized = normalizeDateValue(dateStr);
  if (!normalized) return null;
  const [year, month, day] = normalized.split("-").map(Number);
  if (!year || !month || !day) return null;
  const totalMonths = year * 12 + (month - 1) - months;
  const targetYear = Math.floor(totalMonths / 12);
  const targetMonthIndex = ((totalMonths % 12) + 12) % 12;
  const lastDay = new Date(Date.UTC(targetYear, targetMonthIndex + 1, 0)).getUTCDate();
  const targetDay = Math.min(day, lastDay);
  return `${targetYear}-${String(targetMonthIndex + 1).padStart(2, "0")}-${String(targetDay).padStart(2, "0")}`;
}

export function computeDocumentStatus(
  expiryDate: string | null | undefined,
  thresholdDays: number = expiringThresholdDays(),
): DocumentStatus {
  const normalized = normalizeDateValue(expiryDate);
  if (!normalized) return "valid";
  const today = todayIsoDate();
  if (normalized < today) return "expired";
  if (normalized <= addDaysIso(today, thresholdDays)) return "expiring_soon";
  return "valid";
}

export function normalizePlate(input: unknown): string {
  return String(input ?? "")
    .toUpperCase()
    .replace(/[^A-Z0-9]/g, "")
    .slice(0, 32);
}

export function documentStatusLabel(status: string): string {
  switch (status) {
    case "valid":
      return "Valid";
    case "expired":
      return "Expired";
    case "expiring_soon":
      return "Expiring soon";
    default:
      return status;
  }
}

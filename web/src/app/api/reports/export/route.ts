import { authenticateRequest } from "@/lib/auth";
import { csvResponse, stampForFilename, toCsv } from "@/lib/csv";
import { documentStatusLabel } from "@/lib/documents";
import { errorResponse } from "@/lib/http";
import { PERMISSIONS, hasPermission } from "@/lib/permissions";
import { exportDocuments, exportSearchLogs, exportVehicles } from "@/lib/queries";

export async function GET(request: Request) {
  const actor = await authenticateRequest(request);
  if (!actor) {
    return errorResponse("Authentication required", 401);
  }
  if (!hasPermission(actor, PERMISSIONS.REPORTS_EXPORT)) {
    return errorResponse("Permission denied", 403);
  }

  const sp = new URL(request.url).searchParams;
  const report = (sp.get("report") || "search-logs").trim();
  const stamp = stampForFilename();

  if (report === "search-logs") {
    const rows = await exportSearchLogs({
      username: sp.get("user") ?? undefined,
      plate: sp.get("plate") ?? undefined,
      status: sp.get("status") ?? undefined,
      from: sp.get("from") ?? undefined,
      to: sp.get("to") ?? undefined,
    });
    const csv = toCsv(
      [
        "ID",
        "User",
        "Device ID",
        "Device name",
        "Plate",
        "Status",
        "Result summary",
        "Searched at",
        "Latitude",
        "Longitude",
        "Accuracy (m)",
      ],
      rows.map((r) => [
        r.id,
        r.username ?? "",
        r.device_id ?? "",
        r.device_name ?? "",
        r.plate_number,
        r.status,
        r.result_summary ?? "",
        r.searched_at,
        r.latitude ?? "",
        r.longitude ?? "",
        r.location_accuracy_m ?? "",
      ]),
    );
    return csvResponse(`platescan-search-logs-${stamp}.csv`, csv);
  }

  if (report === "vehicles") {
    const rows = await exportVehicles({
      plate: sp.get("plate") ?? undefined,
      documentStatus: sp.get("documentStatus") ?? undefined,
      dueRenewal: sp.get("dueRenewal") ?? undefined,
    });
    const csv = toCsv(
      [
        "ID",
        "Plate",
        "Owner",
        "Registration date",
        "Status",
        "Documents",
        "Valid",
        "Expiring soon",
        "Expired",
        "Last checked",
      ],
      rows.map((r) => [
        r.id,
        r.plate_number,
        r.owner_name ?? "",
        r.registration_date ?? "",
        r.status,
        r.document_count,
        r.valid_count,
        r.expiring_soon_count,
        r.expired_count,
        r.last_checked_at ?? "",
      ]),
    );
    return csvResponse(`platescan-vehicles-${stamp}.csv`, csv);
  }

  const documentReports: Record<
    string,
    { status?: "expired" | "expiring_soon"; dueRenewal?: "this_month" | "next_30_days"; label: string }
  > = {
    "expired-documents": { status: "expired", label: "expired-documents" },
    "expiring-soon": { status: "expiring_soon", label: "expiring-soon" },
    "renewals-this-month": { dueRenewal: "this_month", label: "renewals-this-month" },
  };
  const documentReport = documentReports[report];
  if (!documentReport) {
    return errorResponse("Unknown report", 400);
  }

  const rows = await exportDocuments({
    status: documentReport.status,
    dueRenewal: documentReport.dueRenewal,
  });
  const csv = toCsv(
    ["Plate", "Owner", "Document type", "Issue date", "Expiry date", "Status", "Renewal date", "Source"],
    rows.map((r) => [
      r.plate_number,
      r.owner_name ?? "",
      r.document_type,
      r.issue_date ?? "",
      r.expiry_date ?? "",
      documentStatusLabel(r.computed_status),
      r.renewal_date ?? "",
      r.data_source ?? "",
    ]),
  );
  return csvResponse(`platescan-${documentReport.label}-${stamp}.csv`, csv);
}

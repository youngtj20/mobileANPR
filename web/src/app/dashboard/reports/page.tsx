import { redirect } from "next/navigation";
import {
  AlertTriangle,
  CalendarClock,
  Car,
  Download,
  FileCheck,
  ScrollText,
} from "lucide-react";
import type { LucideIcon } from "lucide-react";
import { getSessionUser } from "@/lib/auth";
import { PERMISSIONS, hasPermission } from "@/lib/permissions";

export const instant = false;

const REPORTS: {
  report: string;
  title: string;
  body: string;
  icon: LucideIcon;
  tint: string;
}[] = [
  {
    report: "search-logs",
    title: "Search logs",
    body: "Every plate lookup with user, device, status, result summary and timestamp.",
    icon: ScrollText,
    tint: "tint-amber",
  },
  {
    report: "vehicles",
    title: "Vehicle register",
    body: "Vehicles with document counts (valid, expiring soon, expired) and last checked time.",
    icon: Car,
    tint: "tint-cyan",
  },
  {
    report: "expired-documents",
    title: "Expired documents",
    body: "Document-level report of expired certificates, licences and registrations.",
    icon: AlertTriangle,
    tint: "tint-red",
  },
  {
    report: "expiring-soon",
    title: "Expiring soon",
    body: "Documents expiring within the configured window (default 30 days).",
    icon: FileCheck,
    tint: "tint-amber",
  },
  {
    report: "renewals-this-month",
    title: "Renewals this month",
    body: "Documents due for renewal before the end of the current month.",
    icon: CalendarClock,
    tint: "tint-green",
  },
];

export default async function ReportsPage() {
  const user = await getSessionUser();
  if (!user) {
    redirect("/login");
  }
  if (!hasPermission(user, PERMISSIONS.REPORTS_EXPORT)) {
    return (
      <div className="page">
        <div className="card">You do not have permission to export reports.</div>
      </div>
    );
  }

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <div className="eyebrow">Reporting</div>
          <h1 className="page-title">Reports &amp; export</h1>
          <p className="page-sub">
            Download operational reports as CSV. Files open directly in spreadsheet apps.
          </p>
        </div>
      </div>

      <div className="report-grid">
        {REPORTS.map((item) => {
          const Icon = item.icon;
          return (
            <section className={`card report-card ${item.tint}`} key={item.report}>
              <span className="report-icon">
                <Icon size={19} />
              </span>
              <div className="card-title">{item.title}</div>
              <div className="card-sub">{item.body}</div>
              <a
                className="btn btn-primary"
                href={`/api/reports/export?report=${item.report}`}
                download
              >
                <Download size={15} />
                Download CSV
              </a>
            </section>
          );
        })}
      </div>
    </div>
  );
}

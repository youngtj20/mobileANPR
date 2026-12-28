import Link from "next/link";
import { redirect } from "next/navigation";
import { ArrowLeft, Car, FileCheck, Search } from "lucide-react";
import { PlateBadge } from "@/components/PlateBadge";
import { getSessionUser } from "@/lib/auth";
import { PERMISSIONS, hasPermission } from "@/lib/permissions";
import { getVehicleDetail } from "@/lib/queries";
import {
  documentStatusLabel,
  formatDate,
  formatDateTime,
  searchStatusLabel,
  statusBadgeClass,
} from "@/lib/format";

export const instant = false;

function Shell({ children }: { children: React.ReactNode }) {
  return (
    <div className="page">
      <div className="page-head">
        <div>
          <div className="eyebrow">Vehicle record</div>
          <h1 className="page-title">Vehicle details</h1>
        </div>
        <Link className="btn btn-ghost" href="/dashboard/vehicles">
          <ArrowLeft size={15} />
          Back to vehicles
        </Link>
      </div>
      {children}
    </div>
  );
}

export default async function VehicleDetailPage({
  params,
}: {
  params: Promise<{ id: string }>;
}) {
  const user = await getSessionUser();
  if (!user) {
    redirect("/login");
  }
  if (!hasPermission(user, PERMISSIONS.VEHICLES_READ)) {
    return (
      <Shell>
        <div className="card">You do not have permission to view vehicles.</div>
      </Shell>
    );
  }

  const { id } = await params;
  const vehicleId = Number(id);
  if (!Number.isInteger(vehicleId) || vehicleId <= 0) {
    return (
      <Shell>
        <div className="card">Invalid vehicle id.</div>
      </Shell>
    );
  }

  const detail = await getVehicleDetail(vehicleId);
  if (!detail) {
    return (
      <Shell>
        <div className="card">This vehicle record could not be found.</div>
      </Shell>
    );
  }

  const { vehicle, documents, recentSearches } = detail;

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <div className="eyebrow">Vehicle record</div>
          <PlateBadge plate={vehicle.plate_number} vehicleType={vehicle.vehicle_type} />
          <p className="page-sub" style={{ marginTop: 10 }}>
            {vehicle.owner_name ? `Owner: ${vehicle.owner_name}` : "No owner details captured"}
          </p>
        </div>
        <Link className="btn btn-ghost" href="/dashboard/vehicles">
          <ArrowLeft size={15} />
          Back to vehicles
        </Link>
      </div>

      <div className="stack">
        <section className="card">
          <div className="card-title">
            <span className="title-icon">
              <Car size={14} />
            </span>
            Vehicle information
          </div>
          <div className="card-sub">Stored in the system of record</div>
          <div className="kv-grid">
            <div>
              <div className="kv-label">Plate number</div>
              <div className="kv-value plate">{vehicle.plate_number}</div>
            </div>
            <div>
              <div className="kv-label">Status</div>
              <div className="kv-value">
                <span className={`badge ${vehicle.status === "active" ? "badge-green" : "badge-muted"}`}>
                  {vehicle.status}
                </span>
              </div>
            </div>
            <div>
              <div className="kv-label">Vehicle make</div>
              <div className="kv-value">{vehicle.vehicle_make || "—"}</div>
            </div>
            <div>
              <div className="kv-label">Vehicle model</div>
              <div className="kv-value">{vehicle.vehicle_model || "—"}</div>
            </div>
            <div>
              <div className="kv-label">Vehicle type</div>
              <div className="kv-value">{vehicle.vehicle_type || "—"}</div>
            </div>
            <div>
              <div className="kv-label">Vehicle colour</div>
              <div className="kv-value">{vehicle.vehicle_colour || "—"}</div>
            </div>
            <div>
              <div className="kv-label">Chassis number</div>
              <div className="kv-value mono" style={{ fontSize: 12 }}>
                {vehicle.chassis_number || "—"}
              </div>
            </div>
            <div>
              <div className="kv-label">Owner</div>
              <div className="kv-value">{vehicle.owner_name || "—"}</div>
            </div>
            <div>
              <div className="kv-label">Owner contact</div>
              <div className="kv-value">{vehicle.owner_contact || "—"}</div>
            </div>
            <div>
              <div className="kv-label">Registration date</div>
              <div className="kv-value">{formatDate(vehicle.registration_date)}</div>
            </div>
            <div>
              <div className="kv-label">Last checked</div>
              <div className="kv-value">{formatDateTime(vehicle.last_checked_at)}</div>
            </div>
            <div>
              <div className="kv-label">First seen</div>
              <div className="kv-value">{formatDateTime(vehicle.created_at)}</div>
            </div>
            <div>
              <div className="kv-label">Last updated</div>
              <div className="kv-value">{formatDateTime(vehicle.updated_at)}</div>
            </div>
          </div>
        </section>

        <section className="card">
          <div className="card-title">
            <span className="title-icon">
              <FileCheck size={14} />
            </span>
            Documents
          </div>
          <div className="card-sub">
            Status is derived from the expiry date (valid, expiring soon, or expired).
          </div>

          {documents.length === 0 ? (
            <div className="empty">No documents are stored for this vehicle yet.</div>
          ) : (
            <div className="table-wrap">
              <table className="table">
                <thead>
                  <tr>
                    <th>Document</th>
                    <th>Issue date</th>
                    <th>Expiry date</th>
                    <th>Status</th>
                    <th>Renewal date</th>
                    <th>Source</th>
                    <th>Duration</th>
                  </tr>
                </thead>
                <tbody>
                  {documents.map((doc) => (
                    <tr key={doc.id}>
                      <td style={{ fontWeight: 600 }}>{doc.document_type}</td>
                      <td>{formatDate(doc.issue_date)}</td>
                      <td>{formatDate(doc.expiry_date)}</td>
                      <td>
                        <span className={statusBadgeClass(doc.computed_status)}>
                          {documentStatusLabel(doc.computed_status)}
                        </span>
                      </td>
                      <td>{formatDate(doc.renewal_date)}</td>
                      <td>{doc.data_source || "—"}</td>
                      <td>{doc.duration_months ? `${doc.duration_months} mo` : "—"}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>

        <section className="card">
          <div className="card-title">
            <span className="title-icon">
              <Search size={14} />
            </span>
            Recent searches
          </div>
          <div className="card-sub">Lookups that resolved to this vehicle</div>
          {recentSearches.length === 0 ? (
            <div className="empty">No searches are linked to this vehicle yet.</div>
          ) : (
            <div className="table-wrap">
              <table className="table">
                <thead>
                  <tr>
                    <th>Time</th>
                    <th>User</th>
                    <th>Device</th>
                    <th>Status</th>
                    <th>Summary</th>
                  </tr>
                </thead>
                <tbody>
                  {recentSearches.map((log) => (
                    <tr key={log.id}>
                      <td className="mono" style={{ fontSize: 12 }}>
                        {formatDateTime(log.searched_at)}
                      </td>
                      <td>{log.username || "—"}</td>
                      <td style={{ fontSize: 12 }}>{log.device_name || "—"}</td>
                      <td>
                        <span className={statusBadgeClass(log.status)}>
                          {searchStatusLabel(log.status)}
                        </span>
                      </td>
                      <td className="muted" style={{ fontSize: 12 }}>
                        {log.result_summary || "—"}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
      </div>
    </div>
  );
}

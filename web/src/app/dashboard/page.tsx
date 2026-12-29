import Link from "next/link";
import { redirect } from "next/navigation";
import {
  AlertTriangle,
  ArrowRight,
  CalendarClock,
  Car,
  CheckCircle2,
  FileCheck,
  MessageSquare,
  Search,
  Smartphone,
} from "lucide-react";
import { PlateBadge } from "@/components/PlateBadge";
import { getSessionUser } from "@/lib/auth";
import { getOverviewStats, listVehicles, recentSearchLogs } from "@/lib/queries";
import {
  formatDate,
  formatDateTime,
  searchStatusLabel,
  statusBadgeClass,
} from "@/lib/format";

export const instant = false;

export default async function DashboardOverviewPage() {
  const user = await getSessionUser();
  if (!user) {
    redirect("/login");
  }

  if (!user.permissions.includes("dashboard.view")) {
    return (
      <div className="page">
        <div className="card">You do not have access to the dashboard.</div>
      </div>
    );
  }

  const [stats, recentSearches, expiredVehicles, renewalVehicles] = await Promise.all([
    getOverviewStats(),
    recentSearchLogs(8),
    listVehicles({ documentStatus: "expired", page: 1, pageSize: 5 }),
    listVehicles({ dueRenewal: "this_month", page: 1, pageSize: 5 }),
  ]);

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <div className="eyebrow">System of record</div>
          <h1 className="page-title">Overview</h1>
          <p className="page-sub">
            Live view of plate searches, vehicles, documents and field devices.
          </p>
        </div>
        <div className="actions-row">
          <Link className="btn btn-ghost" href="/dashboard/search-logs">
            <Search size={15} />
            Search logs
          </Link>
          {user.permissions.includes("devices.read") && (
            <Link className="btn btn-ghost" href="/dashboard/devices">
              <Smartphone size={15} />
              Devices
            </Link>
          )}
          <Link className="btn btn-primary" href="/dashboard/vehicles">
            <Car size={15} />
            Vehicles &amp; documents
          </Link>
        </div>
      </div>

      <div className="stack">
        <div className="stat-grid">
          <div className="stat-card tint-amber">
            <div className="stat-head">
              <span className="stat-icon">
                <Search size={15} />
              </span>
              <span className="stat-label">Total searches</span>
            </div>
            <div className="stat-value">{stats.totalSearches.toLocaleString()}</div>
            <div className="stat-hint">{stats.searchesToday.toLocaleString()} today</div>
          </div>
          <div className="stat-card tint-green">
            <div className="stat-head">
              <span className="stat-icon">
                <CheckCircle2 size={15} />
              </span>
              <span className="stat-label">Successful searches</span>
            </div>
            <div className="stat-value green">{stats.successfulSearches.toLocaleString()}</div>
            <div className="stat-hint">
              {stats.notFoundSearches.toLocaleString()} not found ·{" "}
              {stats.errorSearches.toLocaleString()} errors
            </div>
          </div>
          <div className="stat-card tint-cyan">
            <div className="stat-head">
              <span className="stat-icon">
                <Car size={15} />
              </span>
              <span className="stat-label">Vehicles</span>
            </div>
            <div className="stat-value cyan">{stats.totalVehicles.toLocaleString()}</div>
            <div className="stat-hint">{stats.totalDocuments.toLocaleString()} documents</div>
          </div>
          <div className="stat-card tint-red">
            <div className="stat-head">
              <span className="stat-icon">
                <AlertTriangle size={15} />
              </span>
              <span className="stat-label">Expired documents</span>
            </div>
            <div className="stat-value red">{stats.expiredDocuments.toLocaleString()}</div>
            <div className="stat-hint">
              {stats.expiringSoonDocuments.toLocaleString()} expiring soon
            </div>
          </div>
          <div className="stat-card tint-amber">
            <div className="stat-head">
              <span className="stat-icon">
                <CalendarClock size={15} />
              </span>
              <span className="stat-label">Renewals this month</span>
            </div>
            <div className="stat-value amber">{stats.renewalsThisMonth.toLocaleString()}</div>
            <div className="stat-hint">Available for renewal</div>
          </div>
          <div className="stat-card tint-green">
            <div className="stat-head">
              <span className="stat-icon">
                <FileCheck size={15} />
              </span>
              <span className="stat-label">Valid documents</span>
            </div>
            <div className="stat-value green">{stats.validDocuments.toLocaleString()}</div>
            <div className="stat-hint">Not yet expiring</div>
          </div>
          <div className="stat-card tint-cyan">
            <div className="stat-head">
              <span className="stat-icon">
                <Smartphone size={15} />
              </span>
              <span className="stat-label">Devices</span>
            </div>
            <div className="stat-value cyan">{stats.totalDevices.toLocaleString()}</div>
            <div className="stat-hint">
              {stats.suspendedDevices.toLocaleString()} suspended
            </div>
          </div>
          <div className="stat-card tint-violet">
            <div className="stat-head">
              <span className="stat-icon">
                <MessageSquare size={15} />
              </span>
              <span className="stat-label">Messages sent</span>
            </div>
            <div className="stat-value amber">{stats.totalMessages.toLocaleString()}</div>
            <div className="stat-hint">Admin · customer · predefined</div>
          </div>
        </div>

        <div className="grid-2">
          <section className="card">
            <div className="toolbar" style={{ marginBottom: 12 }}>
              <div>
                <div className="card-title">
                  <span className="title-icon">
                    <Search size={14} />
                  </span>
                  Recent searches
                </div>
                <div className="card-sub" style={{ marginBottom: 0 }}>
                  Latest plate lookups recorded by the mobile app.
                </div>
              </div>
              <Link className="link link-arrow" href="/dashboard/search-logs">
                View all
                <ArrowRight size={13} />
              </Link>
            </div>

            {recentSearches.length === 0 ? (
              <div className="empty">
                No searches yet. Searches from the mobile app will appear here.
              </div>
            ) : (
              <div className="table-wrap">
                <table className="table">
                  <thead>
                    <tr>
                      <th>Time</th>
                      <th>User</th>
                      <th>Plate</th>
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
                        <td>
                          {log.vehicle_id ? (
                            <Link
                              href={`/dashboard/vehicles/${log.vehicle_id}`}
                              title={`View vehicle details for ${log.plate_number}`}
                            >
                              <PlateBadge
                                plate={log.plate_number}
                                vehicleType={log.vehicle_type}
                                size="sm"
                                notFound={log.status === "not_found"}
                              />
                            </Link>
                          ) : (
                            <PlateBadge
                              plate={log.plate_number}
                              vehicleType={log.vehicle_type}
                              size="sm"
                              notFound={log.status === "not_found"}
                            />
                          )}
                        </td>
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

          <div className="stack">
            <section className="card">
              <div className="toolbar" style={{ marginBottom: 12 }}>
                <div>
                  <div className="card-title">
                    <span className="title-icon">
                      <AlertTriangle size={14} />
                    </span>
                    Vehicles with expired documents
                  </div>
                  <div className="card-sub" style={{ marginBottom: 0 }}>
                    Needs immediate attention.
                  </div>
                </div>
                <Link className="link link-arrow" href="/dashboard/vehicles?documentStatus=expired">
                  View all
                  <ArrowRight size={13} />
                </Link>
              </div>

              {expiredVehicles.rows.length === 0 ? (
                <div className="empty">No expired documents on record.</div>
              ) : (
                <div className="doc-list">
                  {expiredVehicles.rows.map((vehicle) => (
                    <div className="doc-item" key={vehicle.id}>
                      <div>
                        <div className="plate">
                          <Link href={`/dashboard/vehicles/${vehicle.id}`}>
                            {vehicle.plate_number}
                          </Link>
                        </div>
                        <div className="doc-meta">
                          Last checked {formatDateTime(vehicle.last_checked_at)}
                        </div>
                      </div>
                      <span className="badge badge-red">
                        {vehicle.expired_count} expired
                      </span>
                    </div>
                  ))}
                </div>
              )}
            </section>

            <section className="card">
              <div className="toolbar" style={{ marginBottom: 12 }}>
                <div>
                  <div className="card-title">
                    <span className="title-icon">
                      <CalendarClock size={14} />
                    </span>
                    Due for renewal this month
                  </div>
                  <div className="card-sub" style={{ marginBottom: 0 }}>
                    Documents expiring before month end.
                  </div>
                </div>
                <Link className="link link-arrow" href="/dashboard/vehicles?dueRenewal=this_month">
                  View all
                  <ArrowRight size={13} />
                </Link>
              </div>

              {renewalVehicles.rows.length === 0 ? (
                <div className="empty">Nothing is due for renewal this month.</div>
              ) : (
                <div className="doc-list">
                  {renewalVehicles.rows.map((vehicle) => (
                    <div className="doc-item" key={vehicle.id}>
                      <div>
                        <div className="plate">
                          <Link href={`/dashboard/vehicles/${vehicle.id}`}>
                            {vehicle.plate_number}
                          </Link>
                        </div>
                        <div className="doc-meta">
                          {vehicle.expiring_soon_count} expiring soon ·{" "}
                          {vehicle.expired_count} expired
                        </div>
                      </div>
                      <span className="badge badge-amber">
                        {formatDate(vehicle.last_checked_at)}
                      </span>
                    </div>
                  ))}
                </div>
              )}
            </section>
          </div>
        </div>
      </div>
    </div>
  );
}

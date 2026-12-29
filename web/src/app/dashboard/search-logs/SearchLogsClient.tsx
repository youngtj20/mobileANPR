"use client";

import { useEffect, useMemo, useState } from "react";
import type { FormEvent } from "react";
import Link from "next/link";
import { Download, Filter, RotateCcw } from "lucide-react";
import { LocationLink } from "@/components/LocationLink";
import { PlateBadge } from "@/components/PlateBadge";
import { VehicleLoader } from "@/components/VehicleLoader";
import { formatDateTime, searchStatusLabel, statusBadgeClass } from "@/lib/format";

type SearchLog = {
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

type Filters = {
  user: string;
  plate: string;
  status: string;
  from: string;
  to: string;
};

type LogResponse = {
  rows: SearchLog[];
  total: number;
  page: number;
  totalPages: number;
};

const EMPTY_FILTERS: Filters = { user: "", plate: "", status: "", from: "", to: "" };

export function SearchLogsClient() {
  const [filters, setFilters] = useState<Filters>(EMPTY_FILTERS);
  const [applied, setApplied] = useState<Filters>(EMPTY_FILTERS);
  const [page, setPage] = useState(1);
  const [data, setData] = useState<LogResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const queryString = useMemo(() => {
    const params = new URLSearchParams();
    if (applied.user.trim()) params.set("user", applied.user.trim());
    if (applied.plate.trim()) params.set("plate", applied.plate.trim());
    if (applied.status) params.set("status", applied.status);
    if (applied.from) params.set("from", applied.from);
    if (applied.to) params.set("to", applied.to);
    return params.toString();
  }, [applied]);

  useEffect(() => {
    let active = true;
    setLoading(true);
    setError(null);
    const params = new URLSearchParams(queryString);
    params.set("page", String(page));
    params.set("pageSize", "25");
    fetch(`/api/search-logs?${params.toString()}`, { credentials: "same-origin" })
      .then(async (res) => {
        const body = await res.json().catch(() => ({}));
        if (!res.ok) throw new Error(body?.error || "Failed to load search logs");
        return body as LogResponse;
      })
      .then((body) => {
        if (active) {
          setData({
            rows: body.rows ?? [],
            total: body.total ?? 0,
            page: body.page ?? 1,
            totalPages: body.totalPages ?? 1,
          });
        }
      })
      .catch((err) => {
        if (active) setError(err instanceof Error ? err.message : "Failed to load search logs");
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [queryString, page]);

  function onSubmit(event: FormEvent) {
    event.preventDefault();
    setPage(1);
    setApplied({ ...filters });
  }

  function reset() {
    setFilters(EMPTY_FILTERS);
    setApplied(EMPTY_FILTERS);
    setPage(1);
  }

  const exportParams = new URLSearchParams(queryString);
  exportParams.set("report", "search-logs");
  const exportHref = `/api/reports/export?${exportParams.toString()}`;

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <div className="eyebrow">Audit trail</div>
          <h1 className="page-title">Search logs</h1>
          <p className="page-sub">
            Every plate lookup recorded by the mobile app, with user, device and outcome.
          </p>
        </div>
        <a className="btn btn-ghost" href={exportHref} download>
          <Download size={15} />
          Export CSV
        </a>
      </div>

      <div className="stack">
        <form className="card" onSubmit={onSubmit}>
          <div className="filters">
            <div className="field">
              <label htmlFor="filter-user">User / device</label>
              <input
                id="filter-user"
                className="input"
                placeholder="username or device"
                value={filters.user}
                onChange={(event) => setFilters({ ...filters, user: event.target.value })}
              />
            </div>
            <div className="field">
              <label htmlFor="filter-plate">Plate</label>
              <input
                id="filter-plate"
                className="input"
                placeholder="GWA277BR"
                value={filters.plate}
                onChange={(event) => setFilters({ ...filters, plate: event.target.value })}
              />
            </div>
            <div className="field">
              <label htmlFor="filter-status">Status</label>
              <select
                id="filter-status"
                className="select"
                value={filters.status}
                onChange={(event) => setFilters({ ...filters, status: event.target.value })}
              >
                <option value="">All statuses</option>
                <option value="success">Found</option>
                <option value="not_found">Not found</option>
                <option value="error">Error</option>
                <option value="suspended">Suspended</option>
              </select>
            </div>
            <div className="field">
              <label htmlFor="filter-from">From</label>
              <input
                id="filter-from"
                className="input"
                type="date"
                value={filters.from}
                onChange={(event) => setFilters({ ...filters, from: event.target.value })}
              />
            </div>
            <div className="field">
              <label htmlFor="filter-to">To</label>
              <input
                id="filter-to"
                className="input"
                type="date"
                value={filters.to}
                onChange={(event) => setFilters({ ...filters, to: event.target.value })}
              />
            </div>
          </div>
          <div className="actions-row" style={{ marginTop: 12 }}>
            <button className="btn btn-primary" type="submit">
              <Filter size={15} />
              Apply filters
            </button>
            <button className="btn btn-ghost" type="button" onClick={reset}>
              <RotateCcw size={14} />
              Reset
            </button>
          </div>
        </form>

        {error && <div className="banner-error">{error}</div>}

        <section className="card">
          {loading ? (
            <VehicleLoader label="Loading search logs…" />
          ) : !data || data.rows.length === 0 ? (
            <div className="empty">No search logs match these filters.</div>
          ) : (
            <>
              <div className="table-wrap">
                <table className="table">
                  <thead>
                    <tr>
                      <th>Time</th>
                      <th>User</th>
                      <th>Device</th>
                      <th>Location</th>
                      <th>Plate</th>
                      <th>Status</th>
                      <th>Result summary</th>
                      <th>Vehicle</th>
                    </tr>
                  </thead>
                  <tbody>
                    {data.rows.map((log) => (
                      <tr key={log.id}>
                        <td className="mono" style={{ fontSize: 12 }}>
                          {formatDateTime(log.searched_at)}
                        </td>
                        <td>{log.username || "—"}</td>
                        <td style={{ fontSize: 12 }}>
                          <div>{log.device_name || "—"}</div>
                          {log.device_id && (
                            <div className="dim mono" style={{ fontSize: 10.5 }}>
                              {log.device_id}
                            </div>
                          )}
                        </td>
                        <td style={{ fontSize: 12 }}>
                          <LocationLink
                            latitude={log.latitude}
                            longitude={log.longitude}
                            compact
                          />
                        </td>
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
                        <td>
                          {log.vehicle_id ? (
                            <Link className="link" href={`/dashboard/vehicles/${log.vehicle_id}`}>
                              View
                            </Link>
                          ) : (
                            <span className="dim">—</span>
                          )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              <div className="pagination">
                <div>
                  Page {data.page} of {data.totalPages} · {data.total.toLocaleString()} result
                  {data.total === 1 ? "" : "s"}
                </div>
                <div className="pager-buttons">
                  <button
                    className="btn btn-ghost btn-sm"
                    disabled={page <= 1}
                    onClick={() => setPage((current) => Math.max(1, current - 1))}
                  >
                    Previous
                  </button>
                  <button
                    className="btn btn-ghost btn-sm"
                    disabled={page >= data.totalPages}
                    onClick={() => setPage((current) => current + 1)}
                  >
                    Next
                  </button>
                </div>
              </div>
            </>
          )}
        </section>
      </div>
    </div>
  );
}

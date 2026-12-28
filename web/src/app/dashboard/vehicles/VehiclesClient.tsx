"use client";

import { useEffect, useMemo, useState } from "react";
import type { FormEvent } from "react";
import Link from "next/link";
import { Download, Filter, RotateCcw } from "lucide-react";
import { PlateBadge } from "@/components/PlateBadge";
import { VehicleLoader } from "@/components/VehicleLoader";
import { formatDateTime } from "@/lib/format";

type VehicleRow = {
  id: number;
  plate_number: string;
  vehicle_type?: string | null;
  owner_name: string | null;
  registration_date: string | null;
  status: string;
  last_checked_at: string | null;
  document_count: number | string;
  valid_count: number | string;
  expiring_soon_count: number | string;
  expired_count: number | string;
};

type VehiclesResponse = {
  rows: VehicleRow[];
  total: number;
  page: number;
  totalPages: number;
};

type FilterState = {
  plate: string;
  documentStatus: string;
  dueRenewal: string;
};

export function VehiclesClient({ initialFilters }: { initialFilters: FilterState }) {
  const [filters, setFilters] = useState<FilterState>(initialFilters);
  const [applied, setApplied] = useState<FilterState>(initialFilters);
  const [page, setPage] = useState(1);
  const [data, setData] = useState<VehiclesResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const queryString = useMemo(() => {
    const params = new URLSearchParams();
    if (applied.plate.trim()) params.set("plate", applied.plate.trim());
    if (applied.documentStatus) params.set("documentStatus", applied.documentStatus);
    if (applied.dueRenewal) params.set("dueRenewal", applied.dueRenewal);
    return params.toString();
  }, [applied]);

  useEffect(() => {
    let active = true;
    setLoading(true);
    setError(null);
    const params = new URLSearchParams(queryString);
    params.set("page", String(page));
    params.set("pageSize", "25");
    fetch(`/api/vehicles?${params.toString()}`, { credentials: "same-origin" })
      .then(async (res) => {
        const body = await res.json().catch(() => ({}));
        if (!res.ok) throw new Error(body?.error || "Failed to load vehicles");
        return body as VehiclesResponse;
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
        if (active) setError(err instanceof Error ? err.message : "Failed to load vehicles");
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
    const empty: FilterState = { plate: "", documentStatus: "", dueRenewal: "" };
    setFilters(empty);
    setApplied(empty);
    setPage(1);
  }

  const exportParams = new URLSearchParams(queryString);
  exportParams.set("report", "vehicles");
  const exportHref = `/api/reports/export?${exportParams.toString()}`;

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <div className="eyebrow">Registry</div>
          <h1 className="page-title">Vehicles &amp; documents</h1>
          <p className="page-sub">
            Persisted vehicle records with derived document status (valid, expiring soon, expired).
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
              <label htmlFor="vehicle-plate">Plate</label>
              <input
                id="vehicle-plate"
                className="input"
                placeholder="GWA277BR"
                value={filters.plate}
                onChange={(event) => setFilters({ ...filters, plate: event.target.value })}
              />
            </div>
            <div className="field">
              <label htmlFor="vehicle-doc-status">Document status</label>
              <select
                id="vehicle-doc-status"
                className="select"
                value={filters.documentStatus}
                onChange={(event) => setFilters({ ...filters, documentStatus: event.target.value })}
              >
                <option value="">Any document status</option>
                <option value="valid">Has valid documents</option>
                <option value="expiring_soon">Has expiring soon documents</option>
                <option value="expired">Has expired documents</option>
              </select>
            </div>
            <div className="field">
              <label htmlFor="vehicle-renewal">Renewal</label>
              <select
                id="vehicle-renewal"
                className="select"
                value={filters.dueRenewal}
                onChange={(event) => setFilters({ ...filters, dueRenewal: event.target.value })}
              >
                <option value="">Any time</option>
                <option value="this_month">Due this month</option>
                <option value="next_30_days">Due in next 30 days</option>
              </select>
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
            <VehicleLoader label="Loading vehicles…" />
          ) : !data || data.rows.length === 0 ? (
            <div className="empty">No vehicles match these filters.</div>
          ) : (
            <>
              <div className="table-wrap">
                <table className="table">
                  <thead>
                    <tr>
                      <th>Plate</th>
                      <th>Owner</th>
                      <th>Documents</th>
                      <th>Valid</th>
                      <th>Expiring soon</th>
                      <th>Expired</th>
                      <th>Last checked</th>
                      <th />
                    </tr>
                  </thead>
                  <tbody>
                    {data.rows.map((vehicle) => (
                      <tr key={vehicle.id}>
                        <td>
                          <Link href={`/dashboard/vehicles/${vehicle.id}`} className="link">
                            <PlateBadge
                              plate={vehicle.plate_number}
                              vehicleType={vehicle.vehicle_type}
                              size="sm"
                            />
                          </Link>
                        </td>
                        <td>{vehicle.owner_name || <span className="dim">—</span>}</td>
                        <td>{Number(vehicle.document_count)}</td>
                        <td>
                          <span className="badge badge-green">{Number(vehicle.valid_count)}</span>
                        </td>
                        <td>
                          <span className="badge badge-amber">
                            {Number(vehicle.expiring_soon_count)}
                          </span>
                        </td>
                        <td>
                          <span
                            className={
                              Number(vehicle.expired_count) > 0
                                ? "badge badge-red"
                                : "badge badge-muted"
                            }
                          >
                            {Number(vehicle.expired_count)}
                          </span>
                        </td>
                        <td className="mono" style={{ fontSize: 12 }}>
                          {formatDateTime(vehicle.last_checked_at)}
                        </td>
                        <td>
                          <Link className="link" href={`/dashboard/vehicles/${vehicle.id}`}>
                            Open
                          </Link>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              <div className="pagination">
                <div>
                  Page {data.page} of {data.totalPages} · {data.total.toLocaleString()} vehicle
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

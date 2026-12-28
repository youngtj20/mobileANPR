import Link from "next/link";
import { redirect } from "next/navigation";
import { ArrowLeft, MessageSquare, Search, Smartphone } from "lucide-react";
import { getSessionUser } from "@/lib/auth";
import { getDeviceDetail } from "@/lib/devices";
import { PERMISSIONS, hasPermission } from "@/lib/permissions";
import {
  formatDateTime,
  messageCategoryBadgeClass,
  messageCategoryLabel,
  searchStatusLabel,
  statusBadgeClass,
} from "@/lib/format";

export const instant = false;

export default async function DeviceDetailPage({
  params,
}: {
  params: Promise<{ id: string }>;
}) {
  const user = await getSessionUser();
  if (!user) {
    redirect("/login");
  }
  if (!hasPermission(user, PERMISSIONS.DEVICES_READ)) {
    return (
      <div className="page">
        <div className="card">You do not have permission to view devices.</div>
      </div>
    );
  }

  const { id } = await params;
  const deviceId = Number(id);
  if (!Number.isInteger(deviceId) || deviceId <= 0) {
    return (
      <div className="page">
        <div className="card">Invalid device id.</div>
      </div>
    );
  }

  const detail = await getDeviceDetail(deviceId);
  if (!detail) {
    return (
      <div className="page">
        <div className="page-head">
          <div>
            <div className="eyebrow">Device record</div>
            <h1 className="page-title">Device not found</h1>
          </div>
          <Link className="btn btn-ghost" href="/dashboard/devices">
            <ArrowLeft size={15} />
            Back to devices
          </Link>
        </div>
        <div className="card">This device could not be found.</div>
      </div>
    );
  }

  const { device, recentSearches, messages } = detail;

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <div className="eyebrow">Device record</div>
          <h1 className="page-title">{device.device_name || "Unnamed device"}</h1>
          <p className="page-sub mono" style={{ fontSize: 12 }}>
            {device.device_id}
          </p>
        </div>
        <Link className="btn btn-ghost" href="/dashboard/devices">
          <ArrowLeft size={15} />
          Back to devices
        </Link>
      </div>

      <div className="stack">
        <section className="card">
          <div className="card-title">
            <span className="title-icon">
              <Smartphone size={14} />
            </span>
            Device information
          </div>
          <div className="card-sub">
            <span className={statusBadgeClass(device.status)}>{device.status}</span>
            {device.status === "suspended" && device.suspended_reason && (
              <span style={{ marginLeft: 10 }}>Reason: {device.suspended_reason}</span>
            )}
          </div>
          <div className="kv-grid">
            <div>
              <div className="kv-label">Device name</div>
              <div className="kv-value">{device.device_name || "—"}</div>
            </div>
            <div>
              <div className="kv-label">Device ID</div>
              <div className="kv-value mono" style={{ fontSize: 12 }}>
                {device.device_id}
              </div>
            </div>
            <div>
              <div className="kv-label">Model</div>
              <div className="kv-value">{device.model || "—"}</div>
            </div>
            <div>
              <div className="kv-label">OS version</div>
              <div className="kv-value">{device.os_version || "—"}</div>
            </div>
            <div>
              <div className="kv-label">App version</div>
              <div className="kv-value">{device.app_version || "—"}</div>
            </div>
            <div>
              <div className="kv-label">Last seen</div>
              <div className="kv-value">{formatDateTime(device.last_seen_at)}</div>
            </div>
            <div>
              <div className="kv-label">Last IP</div>
              <div className="kv-value">{device.last_seen_ip || "—"}</div>
            </div>
            <div>
              <div className="kv-label">Suspended at</div>
              <div className="kv-value">{formatDateTime(device.suspended_at)}</div>
            </div>
            <div>
              <div className="kv-label">First seen</div>
              <div className="kv-value">{formatDateTime(device.created_at)}</div>
            </div>
            <div>
              <div className="kv-label">Last updated</div>
              <div className="kv-value">{formatDateTime(device.updated_at)}</div>
            </div>
          </div>
        </section>

        <section className="card">
          <div className="card-title">
            <span className="title-icon">
              <Search size={14} />
            </span>
            Recent searches
          </div>
          <div className="card-sub">Plate lookups from this device</div>
          {recentSearches.length === 0 ? (
            <div className="empty">This device has not performed any searches yet.</div>
          ) : (
            <div className="table-wrap">
              <table className="table">
                <thead>
                  <tr>
                    <th>Time</th>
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
                      <td className="plate">{log.plate_number}</td>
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

        <section className="card">
          <div className="card-title">
            <span className="title-icon">
              <MessageSquare size={14} />
            </span>
            Messages sent to this device
          </div>
          <div className="card-sub">Admin, customer and predefined push messages</div>
          {messages.length === 0 ? (
            <div className="empty">No messages have been sent to this device.</div>
          ) : (
            <div className="table-wrap">
              <table className="table">
                <thead>
                  <tr>
                    <th>Sent</th>
                    <th>Category</th>
                    <th>Title</th>
                    <th>Message</th>
                    <th>Status</th>
                  </tr>
                </thead>
                <tbody>
                  {messages.map((message) => (
                    <tr key={message.id}>
                      <td className="mono" style={{ fontSize: 12 }}>
                        {formatDateTime(message.created_at)}
                      </td>
                      <td>
                        <span className={messageCategoryBadgeClass(message.category)}>
                          {messageCategoryLabel(message.category)}
                        </span>
                      </td>
                      <td style={{ fontWeight: 600 }}>{message.title}</td>
                      <td className="muted" style={{ fontSize: 12 }}>
                        {message.body}
                      </td>
                      <td>
                        {message.read_at ? (
                          <span className="badge badge-green">Read</span>
                        ) : message.delivered_at ? (
                          <span className="badge badge-blue">Delivered</span>
                        ) : (
                          <span className="badge badge-muted">Pending</span>
                        )}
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

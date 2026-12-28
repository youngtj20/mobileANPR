"use client";

import { useEffect, useMemo, useState } from "react";
import type { FormEvent } from "react";
import Link from "next/link";
import { Ban, CheckCircle2, MessageSquare, Send, Smartphone, X } from "lucide-react";
import { VehicleLoader } from "@/components/VehicleLoader";
import {
  formatDateTime,
  messageCategoryBadgeClass,
  messageCategoryLabel,
  searchStatusLabel,
  statusBadgeClass,
} from "@/lib/format";

type DeviceRow = {
  id: number;
  device_id: string;
  device_name: string | null;
  model: string | null;
  os_version: string | null;
  app_version: string | null;
  status: "active" | "suspended";
  suspended_reason: string | null;
  suspended_at: string | null;
  last_seen_at: string | null;
  last_seen_ip: string | null;
  created_at: string;
  updated_at: string;
  search_count: number | string;
  message_count: number | string;
  unread_message_count: number | string;
  last_search_at: string | null;
};

type MessageTemplate = {
  id: number;
  template_key: string;
  category: string;
  title: string;
  body: string;
};

type MessageRow = {
  id: number;
  device_id: string;
  device_name: string | null;
  category: string;
  title: string;
  body: string;
  created_at: string;
  delivered_at: string | null;
  read_at: string | null;
};

function deviceLabel(device: DeviceRow): string {
  return device.device_name || device.device_id;
}

export function DevicesClient({ canManage, canSend }: { canManage: boolean; canSend: boolean }) {
  const [filters, setFilters] = useState({ search: "", status: "" });
  const [applied, setApplied] = useState({ search: "", status: "" });
  const [page, setPage] = useState(1);
  const [devices, setDevices] = useState<DeviceRow[]>([]);
  const [total, setTotal] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [busyId, setBusyId] = useState<number | null>(null);

  const [templates, setTemplates] = useState<MessageTemplate[]>([]);
  const [messages, setMessages] = useState<MessageRow[]>([]);

  const [composerDevice, setComposerDevice] = useState<DeviceRow | null>(null);
  const [messageForm, setMessageForm] = useState({
    category: "admin",
    templateKey: "",
    title: "",
    body: "",
  });
  const [sending, setSending] = useState(false);

  const queryString = useMemo(() => {
    const params = new URLSearchParams();
    if (applied.search.trim()) params.set("search", applied.search.trim());
    if (applied.status) params.set("status", applied.status);
    return params.toString();
  }, [applied]);

  async function loadDevices() {
    setLoading(true);
    setError(null);
    try {
      const params = new URLSearchParams(queryString);
      params.set("page", String(page));
      params.set("pageSize", "25");
      const res = await fetch(`/api/devices?${params.toString()}`, { credentials: "same-origin" });
      const body = await res.json().catch(() => ({}));
      if (!res.ok) throw new Error(body?.error || "Failed to load devices");
      setDevices(body.rows ?? []);
      setTotal(body.total ?? 0);
      setTotalPages(body.totalPages ?? 1);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Failed to load devices");
    } finally {
      setLoading(false);
    }
  }

  async function loadTemplates() {
    try {
      const res = await fetch("/api/messages/templates", { credentials: "same-origin" });
      const body = await res.json().catch(() => ({}));
      if (res.ok) setTemplates(body.templates ?? []);
    } catch {
      // Ignore - templates are optional for custom messages.
    }
  }

  async function loadMessages() {
    try {
      const res = await fetch("/api/messages?page=1&pageSize=10", { credentials: "same-origin" });
      const body = await res.json().catch(() => ({}));
      if (res.ok) setMessages(body.rows ?? []);
    } catch {
      // Ignore - the devices table is the primary content.
    }
  }

  useEffect(() => {
    loadDevices();
  }, [queryString, page]);

  useEffect(() => {
    loadTemplates();
    loadMessages();
  }, []);

  function onSubmit(event: FormEvent) {
    event.preventDefault();
    setPage(1);
    setApplied({ ...filters });
  }

  function reset() {
    setFilters({ search: "", status: "" });
    setApplied({ search: "", status: "" });
    setPage(1);
  }

  async function toggleStatus(device: DeviceRow) {
    setError(null);
    setNotice(null);
    const nextStatus = device.status === "active" ? "suspended" : "active";
    let reason = "";
    if (nextStatus === "suspended") {
      const input = window.prompt(
        `Suspend ${deviceLabel(device)}?\nOptional reason (shown on the device):`,
        "",
      );
      if (input === null) return;
      reason = input;
    }

    setBusyId(device.id);
    try {
      const res = await fetch(`/api/devices/${device.id}`, {
        method: "PATCH",
        headers: { "Content-Type": "application/json" },
        credentials: "same-origin",
        body: JSON.stringify({ status: nextStatus, suspendedReason: reason || undefined }),
      });
      const body = await res.json().catch(() => ({}));
      if (!res.ok) {
        setError(body?.error || "Could not update the device");
        return;
      }
      setNotice(
        nextStatus === "suspended"
          ? `${deviceLabel(device)} suspended`
          : `${deviceLabel(device)} reactivated`,
      );
      await loadDevices();
    } catch {
      setError("Network error while updating the device");
    } finally {
      setBusyId(null);
    }
  }

  function openComposer(device: DeviceRow) {
    setError(null);
    setNotice(null);
    const defaultTemplate = templates.find((t) => t.category === "admin") ?? templates[0];
    setComposerDevice(device);
    setMessageForm({
      category: defaultTemplate?.category ?? "admin",
      templateKey: defaultTemplate?.template_key ?? "",
      title: defaultTemplate?.title ?? "",
      body: defaultTemplate?.body ?? "",
    });
  }

  function onTemplateChange(templateKey: string) {
    const template = templates.find((t) => t.template_key === templateKey);
    if (!template) {
      setMessageForm((current) => ({ ...current, templateKey: "" }));
      return;
    }
    setMessageForm({
      category: template.category,
      templateKey: template.template_key,
      title: template.title,
      body: template.body,
    });
  }

  async function sendMessage(event: FormEvent) {
    event.preventDefault();
    if (!composerDevice) return;
    setSending(true);
    setError(null);
    setNotice(null);
    try {
      const res = await fetch(`/api/devices/${composerDevice.id}/messages`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        credentials: "same-origin",
        body: JSON.stringify(messageForm),
      });
      const body = await res.json().catch(() => ({}));
      if (!res.ok) {
        setError(body?.error || "Could not send the message");
        return;
      }
      setNotice(`Message sent to ${deviceLabel(composerDevice)}`);
      setComposerDevice(null);
      await loadDevices();
      await loadMessages();
    } catch {
      setError("Network error while sending the message");
    } finally {
      setSending(false);
    }
  }

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <div className="eyebrow">Field devices</div>
          <h1 className="page-title">Devices &amp; messages</h1>
          <p className="page-sub">
            Devices register automatically when they search. Suspend a device to block searches,
            or send it an admin / customer / predefined message.
          </p>
        </div>
      </div>

      <div className="stack">
        {error && <div className="banner-error">{error}</div>}
        {notice && <div className="banner-ok">{notice}</div>}

        {composerDevice && canSend && (
          <form className="card" onSubmit={sendMessage}>
            <div className="card-title">
              <span className="title-icon">
                <Send size={14} />
              </span>
              Send message to {deviceLabel(composerDevice)}
            </div>
            <div className="card-sub">
              The device receives this on its next heartbeat (within about a minute).
            </div>
            <div className="form-grid" style={{ marginBottom: 12 }}>
              <div className="field">
                <label htmlFor="message-template">Predefined message</label>
                <select
                  id="message-template"
                  className="select"
                  value={messageForm.templateKey}
                  onChange={(event) => onTemplateChange(event.target.value)}
                >
                  <option value="">Custom message</option>
                  {templates.map((template) => (
                    <option key={template.template_key} value={template.template_key}>
                      [{messageCategoryLabel(template.category)}] {template.title}
                    </option>
                  ))}
                </select>
              </div>
              <div className="field">
                <label htmlFor="message-category">Category</label>
                <select
                  id="message-category"
                  className="select"
                  value={messageForm.category}
                  onChange={(event) =>
                    setMessageForm({ ...messageForm, category: event.target.value })
                  }
                >
                  <option value="admin">Admin</option>
                  <option value="customer">Customer</option>
                  <option value="predefined">Predefined</option>
                </select>
              </div>
              <div className="field">
                <label htmlFor="message-title">Title</label>
                <input
                  id="message-title"
                  className="input"
                  value={messageForm.title}
                  onChange={(event) =>
                    setMessageForm({ ...messageForm, title: event.target.value })
                  }
                  placeholder="Message title"
                />
              </div>
            </div>
            <div className="field" style={{ marginBottom: 12 }}>
              <label htmlFor="message-body">Message</label>
              <textarea
                id="message-body"
                className="input"
                rows={3}
                style={{ resize: "vertical", minHeight: 84 }}
                value={messageForm.body}
                onChange={(event) =>
                  setMessageForm({ ...messageForm, body: event.target.value })
                }
                placeholder="Write the message to show on the device…"
                required
              />
            </div>
            <div className="actions-row">
              <button className="btn btn-primary" type="submit" disabled={sending}>
                {sending ? (
                  "Sending…"
                ) : (
                  <>
                    <Send size={15} />
                    Send message
                  </>
                )}
              </button>
              <button
                className="btn btn-ghost"
                type="button"
                disabled={sending}
                onClick={() => setComposerDevice(null)}
              >
                <X size={14} />
                Cancel
              </button>
            </div>
          </form>
        )}

        <form className="card" onSubmit={onSubmit}>
          <div className="filters">
            <div className="field">
              <label htmlFor="device-search">Device name / ID / model</label>
              <input
                id="device-search"
                className="input"
                placeholder="Pixel 8 or device id"
                value={filters.search}
                onChange={(event) => setFilters({ ...filters, search: event.target.value })}
              />
            </div>
            <div className="field">
              <label htmlFor="device-status">Status</label>
              <select
                id="device-status"
                className="select"
                value={filters.status}
                onChange={(event) => setFilters({ ...filters, status: event.target.value })}
              >
                <option value="">All statuses</option>
                <option value="active">Active</option>
                <option value="suspended">Suspended</option>
              </select>
            </div>
          </div>
          <div className="actions-row" style={{ marginTop: 12 }}>
            <button className="btn btn-primary" type="submit">
              Apply filters
            </button>
            <button className="btn btn-ghost" type="button" onClick={reset}>
              Reset
            </button>
          </div>
        </form>

        <section className="card">
          <div className="card-title">
            <span className="title-icon">
              <Smartphone size={14} />
            </span>
            Registered devices
          </div>
          <div className="card-sub">{total.toLocaleString()} device{total === 1 ? "" : "s"}</div>

          {loading ? (
            <VehicleLoader label="Loading devices…" />
          ) : devices.length === 0 ? (
            <div className="empty">No devices registered yet. A device appears after its first search or heartbeat.</div>
          ) : (
            <>
              <div className="table-wrap">
                <table className="table">
                  <thead>
                    <tr>
                      <th>Device</th>
                      <th>Status</th>
                      <th>Model / app</th>
                      <th>Searches</th>
                      <th>Messages</th>
                      <th>Last seen</th>
                      <th>Actions</th>
                    </tr>
                  </thead>
                  <tbody>
                    {devices.map((device) => {
                      const busy = busyId === device.id;
                      return (
                        <tr key={device.id}>
                          <td>
                            <div className="entity-cell">
                              <span className="device-avatar">
                                <Smartphone size={15} />
                              </span>
                              <div style={{ minWidth: 0 }}>
                                <Link className="link" href={`/dashboard/devices/${device.id}`}>
                                  {device.device_name || "Unnamed device"}
                                </Link>
                                <div className="dim mono" style={{ fontSize: 10.5 }}>
                                  {device.device_id}
                                </div>
                              </div>
                            </div>
                          </td>
                          <td>
                            <span className={statusBadgeClass(device.status)}>{device.status}</span>
                            {device.status === "suspended" && device.suspended_reason && (
                              <div className="dim" style={{ fontSize: 11, marginTop: 2 }}>
                                {device.suspended_reason}
                              </div>
                            )}
                          </td>
                          <td style={{ fontSize: 12 }}>
                            <div>{device.model || "—"}</div>
                            {device.app_version && (
                              <div className="dim">app {device.app_version}</div>
                            )}
                          </td>
                          <td>{Number(device.search_count)}</td>
                          <td>
                            {Number(device.message_count)}
                            {Number(device.unread_message_count) > 0 && (
                              <span className="badge badge-amber" style={{ marginLeft: 6 }}>
                                {Number(device.unread_message_count)} unread
                              </span>
                            )}
                          </td>
                          <td className="mono" style={{ fontSize: 12 }}>
                            {formatDateTime(device.last_seen_at)}
                          </td>
                          <td>
                            <div className="actions-row">
                              {canManage && (
                                <button
                                  className={
                                    device.status === "active"
                                      ? "btn btn-danger btn-sm"
                                      : "btn btn-ghost btn-sm"
                                  }
                                  disabled={busy}
                                  onClick={() => toggleStatus(device)}
                                >
                                  {device.status === "active" ? (
                                    <>
                                      <Ban size={13} />
                                      Suspend
                                    </>
                                  ) : (
                                    <>
                                      <CheckCircle2 size={13} />
                                      Activate
                                    </>
                                  )}
                                </button>
                              )}
                              {canSend && (
                                <button
                                  className="btn btn-primary btn-sm"
                                  disabled={busy}
                                  onClick={() => openComposer(device)}
                                >
                                  <Send size={13} />
                                  Message
                                </button>
                              )}
                              <Link className="link" href={`/dashboard/devices/${device.id}`}>
                                Open
                              </Link>
                            </div>
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
              <div className="pagination">
                <div>
                  Page {page} of {totalPages}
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
                    disabled={page >= totalPages}
                    onClick={() => setPage((current) => current + 1)}
                  >
                    Next
                  </button>
                </div>
              </div>
            </>
          )}
        </section>

        <section className="card">
          <div className="card-title">
            <span className="title-icon">
              <MessageSquare size={14} />
            </span>
            Recent messages
          </div>
          <div className="card-sub">Latest push messages sent to devices</div>
          {messages.length === 0 ? (
            <div className="empty">No messages have been sent yet.</div>
          ) : (
            <div className="table-wrap">
              <table className="table">
                <thead>
                  <tr>
                    <th>Sent</th>
                    <th>Device</th>
                    <th>Category</th>
                    <th>Title</th>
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
                        <div>{message.device_name || "Unnamed device"}</div>
                        <div className="dim mono" style={{ fontSize: 10.5 }}>
                          {message.device_id}
                        </div>
                      </td>
                      <td>
                        <span className={messageCategoryBadgeClass(message.category)}>
                          {messageCategoryLabel(message.category)}
                        </span>
                      </td>
                      <td>
                        <div style={{ fontWeight: 600 }}>{message.title}</div>
                        <div className="dim" style={{ fontSize: 11.5 }}>
                          {message.body}
                        </div>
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

"use client";

import { useEffect, useState } from "react";
import type { FormEvent } from "react";
import { Power, Trash2, UserPlus, Users } from "lucide-react";
import { VehicleLoader } from "@/components/VehicleLoader";
import { formatDateTime, statusBadgeClass } from "@/lib/format";

type UserRow = {
  id: number;
  username: string;
  email: string | null;
  full_name: string | null;
  role_id: number;
  role_name: string;
  status: "active" | "disabled";
  last_login_at: string | null;
  created_at: string;
};

type RoleOption = {
  id: number;
  name: string;
  description: string | null;
};

function userInitials(user: UserRow): string {
  const name = (user.full_name || user.username || "?").trim();
  const parts = name.split(/\s+/).filter(Boolean);
  if (parts.length === 0) return "U";
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
  return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase();
}

export function UsersClient() {
  const [users, setUsers] = useState<UserRow[]>([]);
  const [roles, setRoles] = useState<RoleOption[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [busyId, setBusyId] = useState<number | null>(null);

  const [form, setForm] = useState({
    username: "",
    fullName: "",
    email: "",
    password: "",
    roleId: "",
  });
  const [creating, setCreating] = useState(false);

  async function loadAll() {
    setLoading(true);
    setError(null);
    try {
      const [usersRes, rolesRes] = await Promise.all([
        fetch("/api/users", { credentials: "same-origin" }),
        fetch("/api/roles", { credentials: "same-origin" }),
      ]);
      const usersBody = await usersRes.json().catch(() => ({}));
      const rolesBody = await rolesRes.json().catch(() => ({}));
      if (!usersRes.ok) throw new Error(usersBody?.error || "Failed to load users");
      if (!rolesRes.ok) throw new Error(rolesBody?.error || "Failed to load roles");
      setUsers(usersBody.users ?? []);
      setRoles(rolesBody.roles ?? []);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Failed to load users");
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    loadAll();
  }, []);

  useEffect(() => {
    if (!form.roleId && roles.length > 0) {
      const preferred =
        roles.find((role) => role.name === "operator") ??
        roles.find((role) => role.name === "viewer") ??
        roles[0];
      setForm((current) => ({ ...current, roleId: String(preferred.id) }));
    }
  }, [roles, form.roleId]);

  async function createUser(event: FormEvent) {
    event.preventDefault();
    setError(null);
    setNotice(null);
    setCreating(true);
    try {
      const res = await fetch("/api/users", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        credentials: "same-origin",
        body: JSON.stringify({
          username: form.username,
          fullName: form.fullName,
          email: form.email,
          password: form.password,
          roleId: Number(form.roleId),
        }),
      });
      const body = await res.json().catch(() => ({}));
      if (!res.ok) {
        setError(body?.error || "Could not create the user");
        return;
      }
      setNotice(`Created user ${form.username}`);
      setForm((current) => ({ ...current, username: "", fullName: "", email: "", password: "" }));
      await loadAll();
    } catch {
      setError("Network error while creating the user");
    } finally {
      setCreating(false);
    }
  }

  async function patchUser(userId: number, payload: Record<string, unknown>, successMessage: string) {
    setError(null);
    setNotice(null);
    setBusyId(userId);
    try {
      const res = await fetch(`/api/users/${userId}`, {
        method: "PATCH",
        headers: { "Content-Type": "application/json" },
        credentials: "same-origin",
        body: JSON.stringify(payload),
      });
      const body = await res.json().catch(() => ({}));
      if (!res.ok) {
        setError(body?.error || "Could not update the user");
        return;
      }
      setNotice(successMessage);
      await loadAll();
    } catch {
      setError("Network error while updating the user");
    } finally {
      setBusyId(null);
    }
  }

  async function deleteUser(user: UserRow) {
    if (!window.confirm(`Delete ${user.username}? This cannot be undone.`)) return;
    setError(null);
    setNotice(null);
    setBusyId(user.id);
    try {
      const res = await fetch(`/api/users/${user.id}`, {
        method: "DELETE",
        credentials: "same-origin",
      });
      const body = await res.json().catch(() => ({}));
      if (!res.ok) {
        setError(body?.error || "Could not delete the user");
        return;
      }
      setNotice(`Deleted ${user.username}`);
      await loadAll();
    } catch {
      setError("Network error while deleting the user");
    } finally {
      setBusyId(null);
    }
  }

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <div className="eyebrow">Access control</div>
          <h1 className="page-title">Users</h1>
          <p className="page-sub">
            Accounts that can sign in to the dashboard and the mobile app.
          </p>
        </div>
      </div>

      <div className="stack">
        {error && <div className="banner-error">{error}</div>}
        {notice && <div className="banner-ok">{notice}</div>}

        <form className="card" onSubmit={createUser}>
          <div className="card-title">
            <span className="title-icon">
              <UserPlus size={14} />
            </span>
            Create user
          </div>
          <div className="card-sub">The password can be changed later by an administrator.</div>
          <div className="form-grid">
            <div className="field">
              <label htmlFor="new-username">Username</label>
              <input
                id="new-username"
                className="input"
                value={form.username}
                onChange={(event) => setForm({ ...form, username: event.target.value })}
                required
              />
            </div>
            <div className="field">
              <label htmlFor="new-fullname">Full name</label>
              <input
                id="new-fullname"
                className="input"
                value={form.fullName}
                onChange={(event) => setForm({ ...form, fullName: event.target.value })}
              />
            </div>
            <div className="field">
              <label htmlFor="new-email">Email</label>
              <input
                id="new-email"
                className="input"
                type="email"
                value={form.email}
                onChange={(event) => setForm({ ...form, email: event.target.value })}
              />
            </div>
            <div className="field">
              <label htmlFor="new-password">Password</label>
              <input
                id="new-password"
                className="input"
                type="password"
                autoComplete="new-password"
                value={form.password}
                onChange={(event) => setForm({ ...form, password: event.target.value })}
                minLength={6}
                required
                suppressHydrationWarning
              />
            </div>
            <div className="field">
              <label htmlFor="new-role">Role</label>
              <select
                id="new-role"
                className="select"
                value={form.roleId}
                onChange={(event) => setForm({ ...form, roleId: event.target.value })}
              >
                {roles.map((role) => (
                  <option key={role.id} value={String(role.id)}>
                    {role.name}
                  </option>
                ))}
              </select>
            </div>
            <div className="field">
              <button className="btn btn-primary" type="submit" disabled={creating}>
                {creating ? (
                  "Creating…"
                ) : (
                  <>
                    <UserPlus size={15} />
                    Create user
                  </>
                )}
              </button>
            </div>
          </div>
        </form>

        <section className="card">
          <div className="card-title">
            <span className="title-icon">
              <Users size={14} />
            </span>
            All users
          </div>
          <div className="card-sub">{users.length} account{users.length === 1 ? "" : "s"}</div>

          {loading ? (
            <VehicleLoader label="Loading users…" />
          ) : users.length === 0 ? (
            <div className="empty">No users yet.</div>
          ) : (
            <div className="table-wrap">
              <table className="table">
                <thead>
                  <tr>
                    <th>Username</th>
                    <th>Full name</th>
                    <th>Email</th>
                    <th>Role</th>
                    <th>Status</th>
                    <th>Last login</th>
                    <th>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {users.map((user) => (
                    <tr key={user.id}>
                      <td>
                        <div className="entity-cell">
                          <span className="avatar-sm">{userInitials(user)}</span>
                          <span style={{ fontWeight: 700 }}>{user.username}</span>
                        </div>
                      </td>
                      <td>{user.full_name || "—"}</td>
                      <td style={{ fontSize: 12 }}>{user.email || "—"}</td>
                      <td>
                        <select
                          className="select"
                          style={{ minWidth: 120 }}
                          value={String(user.role_id)}
                          disabled={busyId === user.id}
                          onChange={(event) =>
                            patchUser(
                              user.id,
                              { roleId: Number(event.target.value) },
                              `Updated role for ${user.username}`,
                            )
                          }
                        >
                          {roles.map((role) => (
                            <option key={role.id} value={String(role.id)}>
                              {role.name}
                            </option>
                          ))}
                        </select>
                      </td>
                      <td>
                        <span className={statusBadgeClass(user.status)}>{user.status}</span>
                      </td>
                      <td className="mono" style={{ fontSize: 12 }}>
                        {formatDateTime(user.last_login_at)}
                      </td>
                      <td>
                        <div className="actions-row">
                          <button
                            className="btn btn-ghost btn-sm"
                            disabled={busyId === user.id}
                            onClick={() =>
                              patchUser(
                                user.id,
                                { status: user.status === "active" ? "disabled" : "active" },
                                `${user.username} is now ${
                                  user.status === "active" ? "disabled" : "active"
                                }`,
                              )
                            }
                          >
                            <Power size={13} />
                            {user.status === "active" ? "Disable" : "Enable"}
                          </button>
                          <button
                            className="btn btn-danger btn-sm"
                            disabled={busyId === user.id}
                            onClick={() => deleteUser(user)}
                          >
                            <Trash2 size={13} />
                            Delete
                          </button>
                        </div>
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

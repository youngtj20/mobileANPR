"use client";

import { useEffect, useState } from "react";
import type { FormEvent } from "react";
import { Lock, Save, ShieldCheck, Trash2 } from "lucide-react";
import { VehicleLoader } from "@/components/VehicleLoader";

type Permission = {
  id: number;
  code: string;
  description: string | null;
};

type Role = {
  id: number;
  name: string;
  description: string | null;
  permissions: string[];
  user_count?: number;
};

type RoleDraft = {
  name: string;
  description: string;
  permissions: string[];
};

export function RolesClient() {
  const [roles, setRoles] = useState<Role[]>([]);
  const [permissions, setPermissions] = useState<Permission[]>([]);
  const [drafts, setDrafts] = useState<Record<number, RoleDraft>>({});
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [busyId, setBusyId] = useState<number | null>(null);
  const [creating, setCreating] = useState(false);
  const [newRole, setNewRole] = useState({ name: "", description: "", permissions: [] as string[] });

  async function loadAll() {
    setLoading(true);
    setError(null);
    try {
      const [rolesRes, permissionsRes] = await Promise.all([
        fetch("/api/roles", { credentials: "same-origin" }),
        fetch("/api/permissions", { credentials: "same-origin" }),
      ]);
      const rolesBody = await rolesRes.json().catch(() => ({}));
      const permissionsBody = await permissionsRes.json().catch(() => ({}));
      if (!rolesRes.ok) throw new Error(rolesBody?.error || "Failed to load roles");
      if (!permissionsRes.ok) throw new Error(permissionsBody?.error || "Failed to load permissions");

      const loadedRoles: Role[] = rolesBody.roles ?? [];
      setRoles(loadedRoles);
      setPermissions(permissionsBody.permissions ?? []);

      const nextDrafts: Record<number, RoleDraft> = {};
      for (const role of loadedRoles) {
        nextDrafts[role.id] = {
          name: role.name,
          description: role.description ?? "",
          permissions: [...role.permissions],
        };
      }
      setDrafts(nextDrafts);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Failed to load roles");
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    loadAll();
  }, []);

  function togglePermission(roleId: number, code: string, checked: boolean) {
    setDrafts((previous) => {
      const draft = previous[roleId];
      if (!draft) return previous;
      const set = new Set(draft.permissions);
      if (checked) set.add(code);
      else set.delete(code);
      return { ...previous, [roleId]: { ...draft, permissions: [...set] } };
    });
  }

  function updateDraft(roleId: number, field: "name" | "description", value: string) {
    setDrafts((previous) => {
      const draft = previous[roleId];
      if (!draft) return previous;
      return { ...previous, [roleId]: { ...draft, [field]: value } };
    });
  }

  async function createRole(event: FormEvent) {
    event.preventDefault();
    setError(null);
    setNotice(null);
    setCreating(true);
    try {
      const res = await fetch("/api/roles", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        credentials: "same-origin",
        body: JSON.stringify(newRole),
      });
      const body = await res.json().catch(() => ({}));
      if (!res.ok) {
        setError(body?.error || "Could not create the role");
        return;
      }
      setNotice(`Created role ${newRole.name}`);
      setNewRole({ name: "", description: "", permissions: [] });
      await loadAll();
    } catch {
      setError("Network error while creating the role");
    } finally {
      setCreating(false);
    }
  }

  async function saveRole(role: Role) {
    const draft = drafts[role.id];
    if (!draft) return;
    setError(null);
    setNotice(null);
    setBusyId(role.id);
    try {
      const res = await fetch(`/api/roles/${role.id}`, {
        method: "PATCH",
        headers: { "Content-Type": "application/json" },
        credentials: "same-origin",
        body: JSON.stringify(draft),
      });
      const body = await res.json().catch(() => ({}));
      if (!res.ok) {
        setError(body?.error || "Could not update the role");
        return;
      }
      setNotice(`Saved role ${draft.name}`);
      await loadAll();
    } catch {
      setError("Network error while saving the role");
    } finally {
      setBusyId(null);
    }
  }

  async function deleteRole(role: Role) {
    if (!window.confirm(`Delete role "${role.name}"?`)) return;
    setError(null);
    setNotice(null);
    setBusyId(role.id);
    try {
      const res = await fetch(`/api/roles/${role.id}`, {
        method: "DELETE",
        credentials: "same-origin",
      });
      const body = await res.json().catch(() => ({}));
      if (!res.ok) {
        setError(body?.error || "Could not delete the role");
        return;
      }
      setNotice(`Deleted role ${role.name}`);
      await loadAll();
    } catch {
      setError("Network error while deleting the role");
    } finally {
      setBusyId(null);
    }
  }

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <div className="eyebrow">Access control</div>
          <h1 className="page-title">Roles &amp; permissions</h1>
          <p className="page-sub">
            Control what each role can view and manage in the dashboard and API.
          </p>
        </div>
      </div>

      <div className="stack">
        {error && <div className="banner-error">{error}</div>}
        {notice && <div className="banner-ok">{notice}</div>}

        <form className="card" onSubmit={createRole}>
          <div className="card-title">
            <span className="title-icon">
              <ShieldCheck size={14} />
            </span>
            Create role
          </div>
          <div className="card-sub">Pick the permissions this role should have.</div>
          <div className="form-grid" style={{ marginBottom: 12 }}>
            <div className="field">
              <label htmlFor="new-role-name">Name</label>
              <input
                id="new-role-name"
                className="input"
                value={newRole.name}
                onChange={(event) => setNewRole({ ...newRole, name: event.target.value })}
                required
              />
            </div>
            <div className="field">
              <label htmlFor="new-role-description">Description</label>
              <input
                id="new-role-description"
                className="input"
                value={newRole.description}
                onChange={(event) => setNewRole({ ...newRole, description: event.target.value })}
              />
            </div>
          </div>

          <div className="perm-grid">
            {permissions.map((permission) => (
              <label className="perm-check" key={permission.code}>
                <input
                  type="checkbox"
                  checked={newRole.permissions.includes(permission.code)}
                  onChange={(event) =>
                    setNewRole((current) => {
                      const set = new Set(current.permissions);
                      if (event.target.checked) set.add(permission.code);
                      else set.delete(permission.code);
                      return { ...current, permissions: [...set] };
                    })
                  }
                />
                <span className="mono" style={{ fontSize: 11.5 }}>
                  {permission.code}
                </span>
              </label>
            ))}
          </div>

          <div className="actions-row" style={{ marginTop: 14 }}>
            <button className="btn btn-primary" type="submit" disabled={creating}>
              {creating ? (
                "Creating…"
              ) : (
                <>
                  <ShieldCheck size={15} />
                  Create role
                </>
              )}
            </button>
          </div>
        </form>

        {loading ? (
          <VehicleLoader label="Loading roles…" />
        ) : (
          roles.map((role) => {
            const draft = drafts[role.id];
            const isAdmin = role.name === "admin";
            const busy = busyId === role.id;
            return (
              <section className="card" key={role.id}>
                <div className="role-head">
                  <div style={{ flex: 1 }}>
                    <div className="form-grid">
                      <div className="field">
                        <label>Role name</label>
                        <input
                          className="input"
                          value={draft?.name ?? role.name}
                          disabled={isAdmin || busy}
                          onChange={(event) => updateDraft(role.id, "name", event.target.value)}
                        />
                      </div>
                      <div className="field">
                        <label>Description</label>
                        <input
                          className="input"
                          value={draft?.description ?? role.description ?? ""}
                          disabled={isAdmin || busy}
                          onChange={(event) => updateDraft(role.id, "description", event.target.value)}
                        />
                      </div>
                    </div>
                  </div>
                  <span className="badge badge-blue">
                    {role.user_count ?? 0} user{(role.user_count ?? 0) === 1 ? "" : "s"}
                  </span>
                </div>

                {isAdmin && (
                  <div className="banner-info" style={{ marginBottom: 12 }}>
                    <Lock size={15} />
                    <span>Built-in administrator role. Permissions are locked to prevent lockout.</span>
                  </div>
                )}

                <div className="perm-grid">
                  {permissions.map((permission) => (
                    <label className="perm-check" key={permission.code}>
                      <input
                        type="checkbox"
                        checked={
                          (draft?.permissions ?? role.permissions).includes(permission.code)
                        }
                        disabled={isAdmin || busy}
                        onChange={(event) =>
                          togglePermission(role.id, permission.code, event.target.checked)
                        }
                      />
                      <span className="mono" style={{ fontSize: 11.5 }}>
                        {permission.code}
                      </span>
                    </label>
                  ))}
                </div>

                <div className="actions-row" style={{ marginTop: 14 }}>
                  <button
                    className="btn btn-primary"
                    disabled={isAdmin || busy}
                    onClick={() => saveRole(role)}
                  >
                    <Save size={15} />
                    {busy ? "Saving…" : "Save changes"}
                  </button>
                  <button
                    className="btn btn-danger"
                    disabled={isAdmin || busy || (role.user_count ?? 0) > 0}
                    onClick={() => deleteRole(role)}
                  >
                    <Trash2 size={14} />
                    Delete role
                  </button>
                  {!isAdmin && (role.user_count ?? 0) > 0 && (
                    <span className="dim" style={{ fontSize: 12 }}>
                      Reassign users before deleting this role.
                    </span>
                  )}
                </div>
              </section>
            );
          })
        )}
      </div>
    </div>
  );
}

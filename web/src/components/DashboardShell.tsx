"use client";

import { useEffect } from "react";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import type { ReactNode } from "react";
import {
  Car,
  ChevronRight,
  FileDown,
  LayoutDashboard,
  LogOut,
  ScanLine,
  ScrollText,
  ShieldCheck,
  Smartphone,
  Users,
} from "lucide-react";
import type { LucideIcon } from "lucide-react";
import { ThemeToggle } from "@/components/ThemeToggle";
import type { SessionUser } from "@/lib/types";

const NAV_ITEMS: { href: string; label: string; permission?: string; icon: LucideIcon }[] = [
  { href: "/dashboard", label: "Overview", icon: LayoutDashboard },
  { href: "/dashboard/search-logs", label: "Search logs", permission: "search_logs.read", icon: ScrollText },
  { href: "/dashboard/vehicles", label: "Vehicles & documents", permission: "vehicles.read", icon: Car },
  { href: "/dashboard/devices", label: "Devices & messages", permission: "devices.read", icon: Smartphone },
  { href: "/dashboard/users", label: "Users", permission: "users.manage", icon: Users },
  { href: "/dashboard/roles", label: "Roles & permissions", permission: "roles.manage", icon: ShieldCheck },
  { href: "/dashboard/reports", label: "Reports & export", permission: "reports.export", icon: FileDown },
];

const SECTION_LABELS: { prefix: string; label: string }[] = [
  { prefix: "/dashboard/search-logs", label: "Search logs" },
  { prefix: "/dashboard/vehicles", label: "Vehicles & documents" },
  { prefix: "/dashboard/devices", label: "Devices & messages" },
  { prefix: "/dashboard/users", label: "Users" },
  { prefix: "/dashboard/roles", label: "Roles & permissions" },
  { prefix: "/dashboard/reports", label: "Reports & export" },
  { prefix: "/dashboard", label: "Overview" },
];

function sectionLabel(pathname: string): string {
  const match = SECTION_LABELS.find(
    (item) =>
      pathname === item.prefix ||
      pathname.startsWith(`${item.prefix}/`) ||
      item.prefix === "/dashboard",
  );
  return match?.label ?? "Overview";
}

function initials(name: string): string {
  const parts = name.trim().split(/\s+/).filter(Boolean);
  if (parts.length === 0) return "U";
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
  return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase();
}

export function DashboardShell({ user, children }: { user: SessionUser; children: ReactNode }) {
  const pathname = usePathname();
  const router = useRouter();

  useEffect(() => {
    // Keep the short-lived session alive while the dashboard stays open.
    const timer = setInterval(async () => {
      try {
        const res = await fetch("/api/auth/refresh", {
          method: "POST",
          credentials: "same-origin",
        });
        if (res.status === 401) router.replace("/login");
      } catch {
        // Network hiccup - try again on the next tick.
      }
    }, 45 * 60 * 1000);
    return () => clearInterval(timer);
  }, [router]);

  async function logout() {
    try {
      await fetch("/api/auth/logout", { method: "POST", credentials: "same-origin" });
    } catch {
      // Ignore; cookies are cleared on the next successful call.
    }
    router.replace("/login");
  }

  const visibleItems = NAV_ITEMS.filter(
    (item) => !item.permission || user.permissions.includes(item.permission),
  );
  const displayName = user.fullName || user.username;

  return (
    <div className="app-shell">
      <aside className="sidebar">
        <div className="sidebar-brand">
          <div className="brand-mark">
            <ScanLine size={21} strokeWidth={2.4} />
          </div>
          <div>
            <div className="brand-name">PlateScan</div>
            <div className="brand-sub">ANPR Admin</div>
          </div>
        </div>

        <nav className="nav">
          <div className="nav-label">Navigation</div>
          {visibleItems.map((item) => {
            const Icon = item.icon;
            const active =
              item.href === "/dashboard"
                ? pathname === item.href
                : pathname === item.href || pathname.startsWith(`${item.href}/`);
            return (
              <Link
                key={item.href}
                href={item.href}
                className={`nav-item${active ? " active" : ""}`}
              >
                <Icon className="nav-icon" strokeWidth={2} />
                {item.label}
              </Link>
            );
          })}
        </nav>

        <div className="sidebar-footer">
          <div className="user-card">
            <div className="avatar">{initials(displayName)}</div>
            <div style={{ minWidth: 0 }}>
              <div className="who-name">{displayName}</div>
              <div className="who-role">{user.roleName}</div>
            </div>
          </div>
          <button className="btn btn-ghost btn-sm logout-btn" onClick={logout}>
            <LogOut size={14} />
            Sign out
          </button>
        </div>
      </aside>

      <div className="app-main">
        <header className="topbar">
          <div className="crumbs">
            <span>PlateScan</span>
            <ChevronRight size={13} />
            <strong>{sectionLabel(pathname)}</strong>
          </div>
          <div className="topbar-right">
            <ThemeToggle />
            <span className="status-pill">
              <span className="status-dot" />
              System of record
            </span>
          </div>
        </header>
        {children}
      </div>
    </div>
  );
}

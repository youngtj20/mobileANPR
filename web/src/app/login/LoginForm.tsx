"use client";

import { useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { AlertCircle, Check, LogIn, ScanLine } from "lucide-react";
import { ThemeToggle } from "@/components/ThemeToggle";

export function LoginForm() {
  const router = useRouter();
  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  useEffect(() => {
    let active = true;
    fetch("/api/auth/me", { credentials: "same-origin" })
      .then((res) => {
        if (active && res.ok) router.replace("/dashboard");
      })
      .catch(() => {});
    return () => {
      active = false;
    };
  }, [router]);

  async function onSubmit(event: React.FormEvent) {
    event.preventDefault();
    setError(null);
    setSubmitting(true);
    try {
      const res = await fetch("/api/auth/login", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        credentials: "same-origin",
        body: JSON.stringify({ username, password }),
      });
      const body = await res.json().catch(() => ({}));
      if (!res.ok) {
        setError(body?.error || "Could not sign in");
        return;
      }
      router.replace("/dashboard");
    } catch {
      setError("Network error. Is the server running?");
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <main className="login-page">
      <div className="login-theme">
        <ThemeToggle />
      </div>
      <section className="login-shell">
        <div className="login-hero">
          <div className="login-brand">
            <div className="brand-mark">
              <ScanLine size={21} strokeWidth={2.4} />
            </div>
            <div>
              <div className="brand-name">PlateScan ANPR</div>
              <div className="brand-sub">Admin console</div>
            </div>
          </div>

          <div>
            <h1 className="login-headline">
              Vehicle &amp; document verification, under one roof.
            </h1>
            <p className="login-lede">
              Search every plate, track document status, manage field devices and send targeted
              messages — all from one control room.
            </p>
          </div>

          <ul className="login-features">
            <li>
              <Check size={15} /> System of record for every plate lookup
            </li>
            <li>
              <Check size={15} /> POC, roadworthiness &amp; vehicle licence status
            </li>
            <li>
              <Check size={15} /> Device suspension and admin / customer messages
            </li>
            <li>
              <Check size={15} /> One-click CSV exports for reporting
            </li>
          </ul>

          <p className="login-footnote">On-device recognition · Server-side verification</p>
        </div>

        <div className="login-panel">
          <div className="login-eyebrow">Admin console</div>
          <h2 className="login-title">Sign in</h2>
          <p className="login-sub">Use your PlateScan administrator account to continue.</p>

          <form className="login-form" onSubmit={onSubmit}>
            {error && (
              <div className="banner-error">
                <AlertCircle size={15} />
                <span>{error}</span>
              </div>
            )}
            <div className="field">
              <label htmlFor="username">Username</label>
              <input
                id="username"
                className="input"
                autoComplete="username"
                value={username}
                onChange={(event) => setUsername(event.target.value)}
                placeholder="admin"
                required
                suppressHydrationWarning
              />
            </div>
            <div className="field">
              <label htmlFor="password">Password</label>
              <input
                id="password"
                className="input"
                type="password"
                autoComplete="current-password"
                value={password}
                onChange={(event) => setPassword(event.target.value)}
                placeholder="••••••••"
                required
                suppressHydrationWarning
              />
            </div>
            <button className="btn btn-primary login-submit" type="submit" disabled={submitting}>
              {submitting ? (
                "Signing in…"
              ) : (
                <>
                  <LogIn size={16} />
                  Sign in
                </>
              )}
            </button>
          </form>

          <p className="login-footer">Plate lookups are logged for administrators.</p>
        </div>
      </section>
    </main>
  );
}

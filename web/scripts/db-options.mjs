import fs from "node:fs";

/** Parses a boolean env flag ("1", "true", "yes", "on"). */
export function envFlag(name, defaultValue) {
  const raw = process.env[name];
  if (raw === undefined || raw.trim() === "") return defaultValue;
  return ["1", "true", "yes", "on"].includes(raw.trim().toLowerCase());
}

/**
 * Optional TLS options for the MySQL connection.
 * - DB_SSL=true enables TLS.
 * - DB_SSL_CA=/path/to/ca.pem verifies the server certificate with that CA.
 * - DB_SSL_REJECT_UNAUTHORIZED overrides verification (default: verify only when a CA is given).
 */
export function buildSslOptions() {
  if (!envFlag("DB_SSL", false)) return undefined;
  const caPath = (process.env.DB_SSL_CA || "").trim();
  const ca = caPath ? fs.readFileSync(caPath, "utf8") : undefined;
  const rejectRaw = (process.env.DB_SSL_REJECT_UNAUTHORIZED || "").trim().toLowerCase();
  const rejectUnauthorized =
    rejectRaw === "" ? Boolean(ca) : ["1", "true", "yes", "on"].includes(rejectRaw);
  return ca ? { ca, rejectUnauthorized } : { rejectUnauthorized };
}

/**
 * Shared mysql2 connection options for the CLI scripts.
 *
 * MySQL 8 defaults to `caching_sha2_password`, which needs either a TLS connection or the
 * server's RSA public key. `allowPublicKeyRetrieval` defaults to true so the app also works
 * against a MySQL 8 server over a plain (typically loopback/private) connection; set
 * DB_ALLOW_PUBLIC_KEY_RETRIEVAL=false when connecting over TLS and you want to disable it.
 */
export function buildDbConfig(extra = {}) {
  const ssl = buildSslOptions();
  return {
    host: process.env.DB_HOST || "127.0.0.1",
    port: Number(process.env.DB_PORT || 3306),
    user: process.env.DB_USER || "root",
    password: process.env.DB_PASSWORD ?? "",
    database: process.env.DB_NAME || "platescan",
    allowPublicKeyRetrieval: envFlag("DB_ALLOW_PUBLIC_KEY_RETRIEVAL", true),
    ...(ssl ? { ssl } : {}),
    ...extra,
  };
}

import fs from "node:fs";
import mysql from "mysql2/promise";

declare global {
  var __platescanPool: mysql.Pool | undefined;
}

function envFlag(name: string, defaultValue: boolean): boolean {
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
function buildSslOptions(): { ca?: string; rejectUnauthorized: boolean } | undefined {
  if (!envFlag("DB_SSL", false)) return undefined;
  const caPath = (process.env.DB_SSL_CA ?? "").trim();
  const ca = caPath ? fs.readFileSync(caPath, "utf8") : undefined;
  const rejectRaw = (process.env.DB_SSL_REJECT_UNAUTHORIZED ?? "").trim().toLowerCase();
  const rejectUnauthorized =
    rejectRaw === "" ? Boolean(ca) : ["1", "true", "yes", "on"].includes(rejectRaw);
  return ca ? { ca, rejectUnauthorized } : { rejectUnauthorized };
}

export function getPool(): mysql.Pool {
  if (!globalThis.__platescanPool) {
    const ssl = buildSslOptions();
    globalThis.__platescanPool = mysql.createPool({
      host: process.env.DB_HOST || "127.0.0.1",
      port: Number(process.env.DB_PORT || 3306),
      user: process.env.DB_USER || "root",
      password: process.env.DB_PASSWORD ?? "",
      database: process.env.DB_NAME || "platescan",
      // MySQL 8's default `caching_sha2_password` needs either TLS or the server's RSA public
      // key. Default to allowing key retrieval over a plain (loopback/private) connection; set
      // DB_ALLOW_PUBLIC_KEY_RETRIEVAL=false when connecting over TLS.
      allowPublicKeyRetrieval: envFlag("DB_ALLOW_PUBLIC_KEY_RETRIEVAL", true),
      ...(ssl ? { ssl } : {}),
      waitForConnections: true,
      connectionLimit: 10,
      queueLimit: 0,
      dateStrings: true,
      charset: "utf8mb4_unicode_ci",
    });
  }
  return globalThis.__platescanPool;
}

export async function query<T = Record<string, unknown>>(
  sql: string,
  params: unknown[] = [],
): Promise<T[]> {
  const [rows] = await getPool().query(sql, params);
  return rows as T[];
}

export async function execute(
  sql: string,
  params: unknown[] = [],
): Promise<mysql.ResultSetHeader> {
  const [result] = await getPool().query(sql, params);
  return result as mysql.ResultSetHeader;
}

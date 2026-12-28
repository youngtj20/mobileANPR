import mysql from "mysql2/promise";
import { buildDbConfig } from "./db-options.mjs";

/**
 * Recomputes stored document status values from expiry_date.
 * Run on a schedule (cron / Task Scheduler) so stored `documents.status`
 * stays fresh even when nobody searches. Queries also compute status
 * dynamically, so this job is a convenience, not a correctness requirement.
 */
const thresholdDays = Number(process.env.EXPIRING_SOON_DAYS || 30);

const connection = await mysql.createConnection(buildDbConfig());

try {
  const [result] = await connection.query(
    `UPDATE documents
       SET status = CASE
         WHEN expiry_date IS NULL THEN 'valid'
         WHEN expiry_date < CURDATE() THEN 'expired'
         WHEN expiry_date <= DATE_ADD(CURDATE(), INTERVAL ? DAY) THEN 'expiring_soon'
         ELSE 'valid'
       END,
       updated_at = CURRENT_TIMESTAMP`,
    [thresholdDays],
  );
  console.log(`[recompute-status] Updated ${result.affectedRows} document row(s).`);
} finally {
  await connection.end();
}

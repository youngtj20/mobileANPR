import mysql from "mysql2/promise";

/**
 * Recomputes stored document status values from expiry_date.
 * Run on a schedule (cron / Task Scheduler) so stored `documents.status`
 * stays fresh even when nobody searches. Queries also compute status
 * dynamically, so this job is a convenience, not a correctness requirement.
 */
const thresholdDays = Number(process.env.EXPIRING_SOON_DAYS || 30);

const connection = await mysql.createConnection({
  host: process.env.DB_HOST || "127.0.0.1",
  port: Number(process.env.DB_PORT || 3306),
  user: process.env.DB_USER || "root",
  password: process.env.DB_PASSWORD ?? "",
  database: process.env.DB_NAME || "platescan",
});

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

import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import mysql from "mysql2/promise";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const schemaPath = path.join(__dirname, "schema.sql");
const schema = fs.readFileSync(schemaPath, "utf8");

const connection = await mysql.createConnection({
  host: process.env.DB_HOST || "127.0.0.1",
  port: Number(process.env.DB_PORT || 3306),
  user: process.env.DB_USER || "root",
  password: process.env.DB_PASSWORD ?? "",
  multipleStatements: true,
});

try {
  await connection.query(schema);

  // Idempotent follow-up for databases created by an older schema version.
  try {
    await connection.query("ALTER TABLE search_logs ADD INDEX idx_search_device (device_id)");
  } catch (error) {
    if (error?.code !== "ER_DUP_KEYNAME") throw error;
  }

  const dbName = process.env.DB_NAME || "platescan";
  const extraColumns = [
    ["vehicles", "vehicle_make", "VARCHAR(120) NULL"],
    ["vehicles", "vehicle_model", "VARCHAR(120) NULL"],
    ["vehicles", "vehicle_type", "VARCHAR(80) NULL"],
    ["vehicles", "vehicle_colour", "VARCHAR(80) NULL"],
    ["vehicles", "chassis_number", "VARCHAR(120) NULL"],
    ["vehicles", "engine_number", "VARCHAR(120) NULL"],
  ];
  for (const [table, column, ddl] of extraColumns) {
    const [rows] = await connection.query(
      "SELECT COUNT(*) AS c FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = ? AND TABLE_NAME = ? AND COLUMN_NAME = ?",
      [dbName, table, column],
    );
    if (Number(rows[0]?.c ?? 0) === 0) {
      await connection.query(`ALTER TABLE \`${table}\` ADD COLUMN \`${column}\` ${ddl}`);
    }
  }

  console.log(`[migrate] Schema applied to database "${dbName}".`);
} finally {
  await connection.end();
}

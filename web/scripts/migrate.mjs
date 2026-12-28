import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import mysql from "mysql2/promise";
import { buildDbConfig } from "./db-options.mjs";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const schemaPath = path.join(__dirname, "schema.sql");
const schema = fs.readFileSync(schemaPath, "utf8");

const connection = await mysql.createConnection(buildDbConfig({ multipleStatements: true }));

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
    ["devices", "latitude", "DECIMAL(10,7) NULL"],
    ["devices", "longitude", "DECIMAL(10,7) NULL"],
    ["devices", "location_accuracy_m", "DOUBLE NULL"],
    ["devices", "location_updated_at", "DATETIME NULL"],
    ["search_logs", "latitude", "DECIMAL(10,7) NULL"],
    ["search_logs", "longitude", "DECIMAL(10,7) NULL"],
    ["search_logs", "location_accuracy_m", "DOUBLE NULL"],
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

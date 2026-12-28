/**
 * PM2 ecosystem file for the PlateScan ANPR web backend + dashboard (production).
 *
 * Usage (from the web/ directory):
 *   npm run build
 *   pm2 start ecosystem.config.cjs
 *   pm2 save
 *
 * `next start` loads web/.env.local automatically (DB, AUTH_SECRET, VEHICLE_API_TOKEN, ...).
 */
const fs = require("fs");
const path = require("path");

const logsDir = path.join(__dirname, "logs");
fs.mkdirSync(logsDir, { recursive: true });

module.exports = {
  apps: [
    {
      name: "platescan-web",
      cwd: __dirname,
      script: "node_modules/next/dist/bin/next",
      args: "start -H 0.0.0.0 -p 3000",
      interpreter: "node",
      instances: 1,
      exec_mode: "fork",
      autorestart: true,
      watch: false,
      max_memory_restart: "600M",
      kill_timeout: 5000,
      env: {
        NODE_ENV: "production",
        PORT: "3000",
        HOSTNAME: "0.0.0.0",
      },
      out_file: path.join(logsDir, "pm2-out.log"),
      error_file: path.join(logsDir, "pm2-error.log"),
      merge_logs: true,
      time: true,
    },
  ],
};

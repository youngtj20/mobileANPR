import mysql from "mysql2/promise";
import bcrypt from "bcryptjs";

const dbConfig = {
  host: process.env.DB_HOST || "127.0.0.1",
  port: Number(process.env.DB_PORT || 3306),
  user: process.env.DB_USER || "root",
  password: process.env.DB_PASSWORD ?? "",
  database: process.env.DB_NAME || "platescan",
};

const PERMISSIONS = [
  ["dashboard.view", "View the administrative dashboard"],
  ["vehicle.search", "Search a vehicle / plate number"],
  ["search_logs.read", "View search logs"],
  ["vehicles.read", "View vehicle and document records"],
  ["vehicles.manage", "Edit vehicle and document records"],
  ["devices.read", "View registered devices"],
  ["devices.manage", "Suspend and reactivate devices"],
  ["messages.send", "Send messages to devices"],
  ["users.manage", "Create, edit and disable users"],
  ["roles.manage", "Create, edit and delete roles and permissions"],
  ["reports.export", "Export reports as CSV"],
];

const ROLES = [
  {
    name: "admin",
    description: "Full administrative access",
    permissions: PERMISSIONS.map(([code]) => code),
  },
  {
    name: "operator",
    description: "Can search plates, review logs / vehicles and message devices",
    permissions: [
      "dashboard.view",
      "vehicle.search",
      "search_logs.read",
      "vehicles.read",
      "devices.read",
      "messages.send",
      "reports.export",
    ],
  },
  {
    name: "viewer",
    description: "Read-only dashboard access",
    permissions: ["dashboard.view", "search_logs.read", "vehicles.read", "devices.read"],
  },
];

const MESSAGE_TEMPLATES = [
  {
    key: "admin-renewal-reminder",
    category: "admin",
    title: "Document renewal required",
    body: "One or more documents for this vehicle are due for renewal. Please renew them before the expiry date.",
  },
  {
    key: "admin-contact-office",
    category: "admin",
    title: "Contact the administrator",
    body: "Please contact the PlateScan administrator regarding recent plate searches on this device.",
  },
  {
    key: "customer-doc-expired",
    category: "customer",
    title: "Vehicle document expired",
    body: "A document for your vehicle has expired. Renew it to avoid penalties.",
  },
  {
    key: "customer-inspection-due",
    category: "customer",
    title: "Vehicle inspection due",
    body: "Your vehicle inspection or roadworthiness certificate is due soon.",
  },
  {
    key: "customer-payment-reminder",
    category: "customer",
    title: "Renewal payment reminder",
    body: "Your renewal payment is pending. Kindly complete it before the expiry date.",
  },
  {
    key: "predefined-welcome",
    category: "predefined",
    title: "Welcome to PlateScan",
    body: "Point the camera at a licence plate and tap Search to look up vehicle documents.",
  },
  {
    key: "predefined-docs-verified",
    category: "predefined",
    title: "Documents verified",
    body: "This vehicle has valid documents on record.",
  },
  {
    key: "predefined-renewal-month",
    category: "predefined",
    title: "Renewals this month",
    body: "Some vehicle documents are due for renewal this month. Please check the vehicle details.",
  },
];

const connection = await mysql.createConnection(dbConfig);

try {
  // Permissions
  for (const [code, description] of PERMISSIONS) {
    await connection.query(
      "INSERT INTO permissions (code, description) VALUES (?, ?) ON DUPLICATE KEY UPDATE description = VALUES(description)",
      [code, description],
    );
  }

  // Roles
  for (const role of ROLES) {
    await connection.query(
      "INSERT INTO roles (name, description) VALUES (?, ?) ON DUPLICATE KEY UPDATE description = VALUES(description)",
      [role.name, role.description],
    );
  }

  // Predefined message templates
  for (const template of MESSAGE_TEMPLATES) {
    await connection.query(
      `INSERT INTO message_templates (template_key, category, title, body)
       VALUES (?, ?, ?, ?)
       ON DUPLICATE KEY UPDATE category = VALUES(category), title = VALUES(title), body = VALUES(body)`,
      [template.key, template.category, template.title, template.body],
    );
  }

  // Role -> permission mappings
  const [permissionRows] = await connection.query("SELECT id, code FROM permissions");
  const permissionIdByCode = new Map(permissionRows.map((row) => [row.code, row.id]));

  const [roleRows] = await connection.query("SELECT id, name FROM roles");
  const roleIdByName = new Map(roleRows.map((row) => [row.name, row.id]));

  for (const role of ROLES) {
    const roleId = roleIdByName.get(role.name);
    await connection.query("DELETE FROM role_permissions WHERE role_id = ?", [roleId]);
    for (const code of role.permissions) {
      const permissionId = permissionIdByCode.get(code);
      if (permissionId) {
        await connection.query(
          "INSERT INTO role_permissions (role_id, permission_id) VALUES (?, ?)",
          [roleId, permissionId],
        );
      }
    }
  }

  // Seed administrator
  const adminUsername = process.env.SEED_ADMIN_USERNAME || "admin";
  const adminPassword = process.env.SEED_ADMIN_PASSWORD || "admin123";
  const adminEmail = process.env.SEED_ADMIN_EMAIL || null;
  const adminFullName = process.env.SEED_ADMIN_FULLNAME || "Administrator";
  const adminRoleId = roleIdByName.get("admin");

  const [existing] = await connection.query("SELECT id FROM users WHERE username = ? LIMIT 1", [adminUsername]);
  if (existing.length === 0) {
    const hash = await bcrypt.hash(adminPassword, 10);
    await connection.query(
      "INSERT INTO users (username, email, full_name, password_hash, role_id, status) VALUES (?, ?, ?, ?, ?, 'active')",
      [adminUsername, adminEmail, adminFullName, hash, adminRoleId],
    );
    console.log(`[seed] Created administrator "${adminUsername}".`);
  } else {
    await connection.query(
      "UPDATE users SET role_id = ?, status = 'active' WHERE username = ?",
      [adminRoleId, adminUsername],
    );
    console.log(`[seed] Administrator "${adminUsername}" already exists (role ensured: admin).`);
  }

  console.log("[seed] Permissions, roles and administrator are ready.");
} finally {
  await connection.end();
}

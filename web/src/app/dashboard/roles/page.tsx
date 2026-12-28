import { redirect } from "next/navigation";
import { getSessionUser } from "@/lib/auth";
import { PERMISSIONS, hasPermission } from "@/lib/permissions";
import { RolesClient } from "./RolesClient";

export const instant = false;

export default async function RolesPage() {
  const user = await getSessionUser();
  if (!user) {
    redirect("/login");
  }
  if (!hasPermission(user, PERMISSIONS.ROLES_MANAGE)) {
    return (
      <div className="page">
        <div className="card">You do not have permission to manage roles.</div>
      </div>
    );
  }
  return <RolesClient />;
}

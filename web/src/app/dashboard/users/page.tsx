import { redirect } from "next/navigation";
import { getSessionUser } from "@/lib/auth";
import { PERMISSIONS, hasPermission } from "@/lib/permissions";
import { UsersClient } from "./UsersClient";

export const instant = false;

export default async function UsersPage() {
  const user = await getSessionUser();
  if (!user) {
    redirect("/login");
  }
  if (!hasPermission(user, PERMISSIONS.USERS_MANAGE)) {
    return (
      <div className="page">
        <div className="card">You do not have permission to manage users.</div>
      </div>
    );
  }
  return <UsersClient />;
}

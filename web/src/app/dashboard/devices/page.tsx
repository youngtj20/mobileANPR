import { redirect } from "next/navigation";
import { getSessionUser } from "@/lib/auth";
import { PERMISSIONS, hasPermission } from "@/lib/permissions";
import { DevicesClient } from "./DevicesClient";

export const instant = false;

export default async function DevicesPage() {
  const user = await getSessionUser();
  if (!user) {
    redirect("/login");
  }
  if (!hasPermission(user, PERMISSIONS.DEVICES_READ)) {
    return (
      <div className="page">
        <div className="card">You do not have permission to view devices.</div>
      </div>
    );
  }

  return (
    <DevicesClient
      canManage={hasPermission(user, PERMISSIONS.DEVICES_MANAGE)}
      canSend={hasPermission(user, PERMISSIONS.MESSAGES_SEND)}
    />
  );
}

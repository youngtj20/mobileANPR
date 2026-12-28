import { redirect } from "next/navigation";
import { getSessionUser } from "@/lib/auth";
import { PERMISSIONS, hasPermission } from "@/lib/permissions";
import { SearchLogsClient } from "./SearchLogsClient";

export const instant = false;

export default async function SearchLogsPage() {
  const user = await getSessionUser();
  if (!user) {
    redirect("/login");
  }
  if (!hasPermission(user, PERMISSIONS.SEARCH_LOGS_READ)) {
    return (
      <div className="page">
        <div className="card">You do not have permission to view search logs.</div>
      </div>
    );
  }
  return <SearchLogsClient />;
}

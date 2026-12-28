import { redirect } from "next/navigation";
import { getSessionUser } from "@/lib/auth";
import { PERMISSIONS, hasPermission } from "@/lib/permissions";
import { VehiclesClient } from "./VehiclesClient";

export const instant = false;

type SearchParams = Record<string, string | string[] | undefined>;

function single(value: string | string[] | undefined): string {
  return Array.isArray(value) ? (value[0] ?? "") : (value ?? "");
}

export default async function VehiclesPage({
  searchParams,
}: {
  searchParams: Promise<SearchParams>;
}) {
  const user = await getSessionUser();
  if (!user) {
    redirect("/login");
  }
  if (!hasPermission(user, PERMISSIONS.VEHICLES_READ)) {
    return (
      <div className="page">
        <div className="card">You do not have permission to view vehicles.</div>
      </div>
    );
  }

  const sp = await searchParams;
  return (
    <VehiclesClient
      initialFilters={{
        plate: single(sp.plate),
        documentStatus: single(sp.documentStatus),
        dueRenewal: single(sp.dueRenewal),
      }}
    />
  );
}

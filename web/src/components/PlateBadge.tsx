import { vehicleTypeClass } from "@/lib/format";

export function PlateBadge({
  plate,
  vehicleType,
  size = "md",
  notFound = false,
}: {
  plate: string;
  vehicleType?: string | null;
  size?: "sm" | "md";
  notFound?: boolean;
}) {
  const length = (plate || "").length;
  const fontSize =
    size === "sm"
      ? length <= 8
        ? 13
        : length <= 10
          ? 11
          : length <= 12
            ? 10
            : 9
      : length <= 8
        ? 24
        : length <= 10
          ? 19
          : length <= 12
            ? 16
            : 14;

  return (
    <span
      className={`plate-plate${size === "sm" ? " plate-plate-sm" : ""} ${vehicleTypeClass(vehicleType)}${notFound ? " not-found" : ""}`.replace(/\s+/g, " ").trim()}
      style={{ fontSize }}
    >
      <span className="plate-plate-text">{plate}</span>
      {notFound && (
        <span className="plate-plate-stamp" aria-label="Not found">
          NOT FOUND
        </span>
      )}
    </span>
  );
}

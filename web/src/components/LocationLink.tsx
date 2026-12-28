import { googleMapsLink, parseCoordinates } from "@/lib/format";

export function LocationLink({
  latitude,
  longitude,
  compact = false,
}: {
  latitude: unknown;
  longitude: unknown;
  compact?: boolean;
}) {
  const coords = parseCoordinates(latitude, longitude);
  if (!coords) return <span className="dim">—</span>;
  const label = compact
    ? `${coords.lat.toFixed(4)}, ${coords.lng.toFixed(4)}`
    : `${coords.lat.toFixed(6)}, ${coords.lng.toFixed(6)}`;
  return (
    <a
      className="link mono"
      href={googleMapsLink(coords.lat, coords.lng)}
      target="_blank"
      rel="noreferrer"
      title="Open location in Google Maps"
    >
      {label}
    </a>
  );
}

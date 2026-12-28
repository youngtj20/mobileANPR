"use client";

import { Car } from "lucide-react";

export function VehicleLoader({ label = "Loading…" }: { label?: string }) {
  return (
    <div className="vehicle-loader" role="status" aria-live="polite">
      <div className="vehicle-loader-icon">
        <Car size={26} strokeWidth={2.2} />
        <span className="vehicle-loader-road" />
      </div>
      <div className="vehicle-loader-text">{label}</div>
    </div>
  );
}

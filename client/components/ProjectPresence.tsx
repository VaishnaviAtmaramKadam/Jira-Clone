"use client";

import { Users } from "lucide-react";
import {
  PresenceConnectionState,
  ProjectCollaboratorPresence,
} from "@/lib/useWebSocket";

interface ProjectPresenceProps {
  collaborators: ProjectCollaboratorPresence[];
  state: PresenceConnectionState;
}

export default function ProjectPresence({
  collaborators,
  state,
}: ProjectPresenceProps) {
  if (state === "revoked") return null;

  if (state === "loading") {
    return (
      <span className="text-xs text-[#6B778C]" role="status">
        Loading collaborators…
      </span>
    );
  }

  if (state === "disconnected") {
    return (
      <span className="text-xs text-[#6B778C]" role="status">
        Presence unavailable while disconnected
      </span>
    );
  }

  const visibleCollaborators = collaborators.slice(0, 5);
  const remainingCount = collaborators.length - visibleCollaborators.length;
  const label =
    collaborators.length === 0
      ? "No collaborators online"
      : `${collaborators.length} collaborator${collaborators.length === 1 ? "" : "s"} online`;

  return (
    <div
      className="inline-flex items-center gap-2 text-xs text-[#42526E]"
      role="status"
      aria-label={label}
    >
      <Users className="h-3.5 w-3.5 text-emerald-600" aria-hidden="true" />
      <div className="flex items-center -space-x-1.5" aria-hidden="true">
        {visibleCollaborators.map((collaborator) => (
          <span
            key={collaborator.userId}
            title={collaborator.displayName || "Collaborator"}
            className="inline-flex h-6 w-6 items-center justify-center rounded-full border-2 border-white bg-[#E9F2FF] text-[10px] font-semibold text-[#0747A6]"
          >
            {(collaborator.displayName || "?").trim().charAt(0).toUpperCase()}
          </span>
        ))}
        {remainingCount > 0 && (
          <span className="inline-flex h-6 w-6 items-center justify-center rounded-full border-2 border-white bg-gray-100 text-[9px] font-medium text-[#42526E]">
            +{remainingCount}
          </span>
        )}
      </div>
      <span>{label}</span>
    </div>
  );
}

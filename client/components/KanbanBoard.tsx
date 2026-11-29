"use client";

import {
  closestCorners,
  defaultDropAnimationSideEffects,
  DndContext,
  DragEndEvent,
  DragOverlay,
  DragStartEvent,
  KeyboardSensor,
  PointerSensor,
  useSensor,
  useSensors,
} from "@dnd-kit/core";
import { usePathname, useRouter, useSearchParams } from "next/navigation";
import React, { useCallback, useEffect, useRef, useState } from "react";
import KanbanColumn from "./KanbanColumn";
import { createPortal } from "react-dom";
import KanbanCard from "./KanbanCard";
import IssueModel from "./IssueModel";
import axiosInstance from "@/lib/Axiosinstance";
import { useAuth } from "@/lib/AuthContext";
import { AlertCircle, X } from "lucide-react";
import { useWebSocket, WebSocketEventPayload } from "@/lib/useWebSocket";
import ProjectPresence from "./ProjectPresence";

const STATUS_COLUMNS = [
  { id: "TODO", title: "To Do" },
  { id: "IN_PROGRESS", title: "In Progress" },
  { id: "DONE", title: "Done" },
];

interface KanbanBoardProps {
  onlyMyIssues?: boolean;
  recentlyUpdated?: boolean;
}

const normalizeStatus = (status: string | null | undefined): string => {
  if (!status) return "TODO";

  const upper = status.trim().toUpperCase().replace(/[\s-]+/g, "_");

  if (upper === "DONE" || upper === "COMPLETED") {
    return "DONE";
  }

  if (
    upper === "IN_PROGRESS" ||
    upper === "IN_REVIEW" ||
    upper === "IN_DEVELOPMENT"
  ) {
    return "IN_PROGRESS";
  }

  return "TODO";
};

const KanbanBoard = ({
  onlyMyIssues = false,
  recentlyUpdated = false,
}: KanbanBoardProps) => {
  const { selectedProject, user } = useAuth();

  const searchParams = useSearchParams();
  const router = useRouter();
  const pathname = usePathname();

  const searchQuery = searchParams.get("search")?.toLowerCase() || "";

  const [issues, setIssues] = useState<any[]>([]);
  const [activeIssue, setActiveIssue] = useState<any | null>(null);
  const [selectedIssue, setSelectedIssue] = useState<any | null>(null);
  const [loading, setLoading] = useState(false);
  const [transitionError, setTransitionError] = useState<string | null>(null);
  const [revokedProjectId, setRevokedProjectId] = useState<string | null>(null);

  const revokedProjectIdRef = useRef<string | null>(null);

  // Stable mount flag for portal
  const [isMounted, setIsMounted] = useState(false);

  useEffect(() => {
    setIsMounted(true);
  }, []);

  // Open an issue and add its ID to the URL.
  // Existing query parameters, such as search, are preserved.
  const handleIssueClick = (issue: any) => {
    if (!issue?.id) return;

    setSelectedIssue(issue);

    const params = new URLSearchParams(searchParams.toString());
    params.set("selectedIssue", String(issue.id));
    params.delete("issueId");

    router.push(`${pathname}?${params.toString()}`, {
      scroll: false,
    });
  };

  // Close the issue modal and remove issue-related query parameters.
  const closeModal = () => {
    setSelectedIssue(null);

    const params = new URLSearchParams(searchParams.toString());
    params.delete("selectedIssue");
    params.delete("issueId");

    const query = params.toString();

    router.replace(query ? `${pathname}?${query}` : pathname, {
      scroll: false,
    });
  };

  const sensors = useSensors(
    useSensor(PointerSensor, {
      activationConstraint: { distance: 5 },
    }),
    useSensor(KeyboardSensor)
  );

  /* =====================
     Fetch issues
  ===================== */

  const fetchIssues = useCallback(async () => {
    if (!selectedProject?.id) return;

    if (revokedProjectIdRef.current === selectedProject.id) {
      return;
    }

    try {
      setLoading(true);

      const res = await axiosInstance.get(
        `/api/issues/project/${selectedProject.id}`
      );

      if (revokedProjectIdRef.current === selectedProject.id) {
        return;
      }

      setIssues(res.data || []);
    } catch (err) {
      console.error("Failed to load issues", err);
    } finally {
      setLoading(false);
    }
  }, [selectedProject?.id, revokedProjectId]);

  useEffect(() => {
    revokedProjectIdRef.current = null;
    setRevokedProjectId(null);
  }, [selectedProject?.id]);

  useEffect(() => {
    fetchIssues();
  }, [fetchIssues]);

  // Synchronize the selected issue with the URL.
  // Supports direct links, refresh, and browser Back/Forward navigation.
  useEffect(() => {
    const targetIssueId =
      searchParams.get("selectedIssue") || searchParams.get("issueId");

    if (!targetIssueId) {
      setSelectedIssue(null);
      return;
    }

    const foundIssue = issues.find(
      (issue) => String(issue.id) === String(targetIssueId)
    );

    if (foundIssue) {
      setSelectedIssue(foundIssue);
      return;
    }

    let cancelled = false;

    axiosInstance
      .get(`/api/issues/${encodeURIComponent(targetIssueId)}`)
      .then((res) => {
        if (!cancelled && res.data) {
          setSelectedIssue(res.data);
        }
      })
      .catch((err) => {
        if (!cancelled) {
          console.error(
            "Failed to fetch target issue from URL param",
            err
          );
          setSelectedIssue(null);
        }
      });

    return () => {
      cancelled = true;
    };
  }, [searchParams, issues]);

  /* =====================
     WebSocket Real-time Sync
  ===================== */

  const handleIssueEvent = useCallback((event: WebSocketEventPayload) => {
    const { eventType, payload } = event;

    if (!payload) return;

    if (eventType === "ISSUE_CREATED") {
      setIssues((prev) => {
        if (prev.some((i) => i.id === payload.id)) {
          return prev.map((i) =>
            i.id === payload.id ? { ...i, ...payload } : i
          );
        }

        return [...prev, payload];
      });
    } else if (
      eventType === "ISSUE_UPDATED" ||
      eventType === "ISSUE_STATUS_CHANGED"
    ) {
      setIssues((prev) =>
        prev.map((i) =>
          i.id === payload.id ? { ...i, ...payload } : i
        )
      );

      setSelectedIssue((prev: any) =>
        prev?.id === payload.id ? { ...prev, ...payload } : prev
      );
    } else if (eventType === "ISSUE_DELETED") {
      const deletedId = payload.id || payload.issueId;

      setIssues((prev) =>
        prev.filter((i) => i.id !== deletedId)
      );

      setSelectedIssue((prev: any) =>
        prev?.id === deletedId ? null : prev
      );
    }
  }, []);

  const handleSprintEvent = useCallback(
    (_event: WebSocketEventPayload) => {
      fetchIssues();
    },
    [selectedProject?.id]
  );

  const handleAccessRevoked = useCallback((projectId: string) => {
    revokedProjectIdRef.current = projectId;
    setRevokedProjectId(projectId);
    setIssues([]);
    setSelectedIssue(null);
    setActiveIssue(null);
  }, []);

  const {
    isConnected,
    isAccessRevoked,
    collaborators,
    presenceState,
  } = useWebSocket({
    projectId: selectedProject?.id,
    userId: user?.id,
    onIssueEvent: handleIssueEvent,
    onSprintEvent: handleSprintEvent,
    onReconnect: fetchIssues,
    onAccessRevoked: handleAccessRevoked,
  });

  /* =====================
     Drag handlers
  ===================== */

  const onDragStart = (event: DragStartEvent) => {
    const issue = issues.find(
      (i) => i.id === event.active.id
    );

    setActiveIssue(issue || null);
    setTransitionError(null);
  };

  const onDragEnd = async (event: DragEndEvent) => {
    setActiveIssue(null);

    const { active, over } = event;

    if (!over) return;

    const issueId = active.id as string;
    let targetStatus: string | null = null;

    // Check if dropped directly on a column.
    if (STATUS_COLUMNS.some((col) => col.id === over.id)) {
      targetStatus = over.id as string;
    } else {
      // Check if dropped on another card.
      const overIssue = issues.find(
        (i) => i.id === over.id
      );

      if (overIssue) {
        targetStatus = normalizeStatus(overIssue.status);
      }
    }

    if (
      !targetStatus ||
      !STATUS_COLUMNS.some((col) => col.id === targetStatus)
    ) {
      return;
    }

    const issue = issues.find(
      (i) => i.id === issueId
    );

    if (!issue || normalizeStatus(issue.status) === targetStatus) {
      return;
    }

    const updatedIssue = {
      ...issue,
      status: targetStatus,
      updatedAt: new Date().toISOString(),
    };

    try {
      // Optimistic update
      setIssues((prev) =>
        prev.map((i) =>
          i.id === issueId ? updatedIssue : i
        )
      );

      await axiosInstance.put(`/api/issues/${issueId}`, {
        title: updatedIssue.title,
        description: updatedIssue.description,
        type: updatedIssue.type,
        priority: updatedIssue.priority,
        status: targetStatus,
        projectId: updatedIssue.projectId,
        reporterId: updatedIssue.reporterId,
        assigneeId: updatedIssue.assigneeId,
        sprintId: updatedIssue.sprintId ?? null,
        order: updatedIssue.order ?? 0,
        comments: updatedIssue.comments ?? [],
        updatedAt: updatedIssue.updatedAt,
      });

      setTransitionError(null);

      // Re-fetch to sync any cascade updates.
      fetchIssues();
    } catch (err: any) {
      console.error("Failed to update issue status", err);

      // Revert optimistic update.
      setIssues((prev) =>
        prev.map((i) =>
          i.id === issueId ? issue : i
        )
      );

      const errorMessage =
        err.response?.data?.message ||
        err.response?.data?.error ||
        "Action blocked: Check that all dependent tasks are resolved or subtasks are completed.";

      setTransitionError(errorMessage);
    }
  };

  // Add calculated isBlocked and normalizedStatus properties.
  const augmentedIssues = issues.map((issue) => {
    const normStatus = normalizeStatus(issue.status);

    const hasUnresolvedDeps =
      issue.dependencyIssueIds &&
      issue.dependencyIssueIds.length > 0 &&
      issue.dependencyIssueIds.some((depId: string) => {
        const dep = issues.find((i) => i.id === depId);

        return !dep || normalizeStatus(dep.status) !== "DONE";
      });

    return {
      ...issue,
      normalizedStatus: normStatus,
      isBlocked: Boolean(
        hasUnresolvedDeps && normStatus !== "DONE"
      ),
    };
  });

  if (!selectedProject) {
    return (
      <div className="flex h-full items-center justify-center text-sm text-[#6B778C]">
        Select a project to view the board
      </div>
    );
  }

  return (
    <DndContext
      sensors={sensors}
      collisionDetection={closestCorners}
      onDragStart={onDragStart}
      onDragEnd={onDragEnd}
    >
      <div className="flex h-full flex-col">
        {/* Blocked Transition Error Banner */}
        {transitionError && (
          <div className="mb-4 flex items-center justify-between rounded-md bg-red-50 border border-red-200 p-3 text-sm text-red-800 shrink-0">
            <div className="flex items-center gap-2">
              <AlertCircle className="h-4 w-4 shrink-0 text-red-600" />
              <span className="font-medium">
                {transitionError}
              </span>
            </div>

            <button
              onClick={() => setTransitionError(null)}
              className="text-red-500 hover:text-red-700 p-1"
            >
              <X className="h-4 w-4" />
            </button>
          </div>
        )}

        {/* Real-time status badge */}
        <div className="mb-3 flex items-center justify-between shrink-0">
          <div className="flex items-center gap-2">
            {isAccessRevoked &&
            revokedProjectId === selectedProject?.id ? (
              <span className="inline-flex items-center gap-1.5 rounded-full bg-red-50 px-2.5 py-0.5 text-xs font-medium text-red-700 border border-red-200">
                Project access revoked
              </span>
            ) : isConnected ? (
              <span className="inline-flex items-center gap-1.5 rounded-full bg-emerald-50 px-2.5 py-0.5 text-xs font-medium text-emerald-700 border border-emerald-200">
                <span className="relative flex h-2 w-2">
                  <span className="animate-ping absolute inline-flex h-full w-full rounded-full bg-emerald-400 opacity-75"></span>
                  <span className="relative inline-flex rounded-full h-2 w-2 bg-emerald-500"></span>
                </span>
                Connected
              </span>
            ) : (
              <span className="inline-flex items-center gap-1.5 rounded-full bg-amber-50 px-2.5 py-0.5 text-xs font-medium text-amber-700 border border-amber-200">
                <span className="h-1.5 w-1.5 rounded-full bg-amber-400"></span>
                Connecting real-time...
              </span>
            )}

            {!isAccessRevoked && (
              <ProjectPresence
                collaborators={collaborators}
                state={presenceState}
              />
            )}
          </div>
        </div>

        {loading ? (
          <div className="flex h-full items-center justify-center text-sm text-[#6B778C]">
            Loading board...
          </div>
        ) : (
          <div className="flex flex-1 gap-4 pb-4 overflow-x-auto">
            {STATUS_COLUMNS.map((column) => {
              const columnIssues = augmentedIssues
                .filter(
                  (issue) => issue.normalizedStatus === column.id
                )
                .filter(
                  (issue) =>
                    issue?.title?.toLowerCase().includes(searchQuery) ||
                    issue?.key?.toLowerCase().includes(searchQuery)
                )
                .filter((issue) => {
                  if (!onlyMyIssues) return true;

                  const assigneeId = String(issue?.assigneeId ?? "")
                    .trim()
                    .toLowerCase();
                  const currentUserId = String(user?.id ?? "")
                    .trim()
                    .toLowerCase();
                  const currentUserEmail = String(user?.email ?? "")
                    .trim()
                    .toLowerCase();

                  return (
                    assigneeId.length > 0 &&
                    (assigneeId === currentUserId ||
                      (currentUserEmail.length > 0 &&
                        assigneeId === currentUserEmail))
                  );
                })
                .sort((a, b) => {
                  if (recentlyUpdated) {
                    const aUpdatedAt = Date.parse(a.updatedAt || "") || 0;
                    const bUpdatedAt = Date.parse(b.updatedAt || "") || 0;

                    if (aUpdatedAt !== bUpdatedAt) {
                      return bUpdatedAt - aUpdatedAt;
                    }
                  }

                  const aOrder = Number(a.order) || 0;
                  const bOrder = Number(b.order) || 0;
                  return aOrder - bOrder;
                });

              return (
                <KanbanColumn
                  key={column.id}
                  column={column}
                  issues={columnIssues}
                  onIssueClick={handleIssueClick}
                />
              );
            })}
          </div>
        )}
      </div>

      {/* Issue Modal */}
      <IssueModel
        issue={selectedIssue}
        isOpen={!!selectedIssue}
        onClose={closeModal}
        onUpdate={fetchIssues}
      />

      {/* Stable DragOverlay portal */}
      {isMounted &&
        !loading &&
        createPortal(
          <DragOverlay
            dropAnimation={{
              sideEffects: defaultDropAnimationSideEffects({
                styles: { active: { opacity: "0.5" } },
              }),
            }}
          >
            {activeIssue ? (
              <KanbanCard
                issue={activeIssue}
                isBlocked={activeIssue.isBlocked}
                isOverlay
              />
            ) : null}
          </DragOverlay>,
          document.body
        )}
    </DndContext>
  );
};

export default KanbanBoard;

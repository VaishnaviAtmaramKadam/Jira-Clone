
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

import {
  usePathname,
  useRouter,
  useSearchParams,
} from "next/navigation";

import React, {
  useCallback,
  useEffect,
  useRef,
  useState,
} from "react";

import { createPortal } from "react-dom";

import KanbanColumn from "./KanbanColumn";
import KanbanCard from "./KanbanCard";
import IssueModel from "./IssueModel";

import axiosInstance from "@/lib/Axiosinstance";
import { useAuth } from "@/lib/AuthContext";

import { AlertCircle, X } from "lucide-react";

import {
  useWebSocket,
  WebSocketEventPayload,
} from "@/lib/useWebSocket";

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

const normalizeStatus = (
  status: string | null | undefined
): string => {
  if (!status) return "TODO";

  const upper = status
    .trim()
    .toUpperCase()
    .replace(/[\s-]+/g, "_");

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

  const searchQuery =
    searchParams.get("search")?.toLowerCase() || "";

  const [issues, setIssues] = useState<any[]>([]);
  const [activeIssue, setActiveIssue] = useState<any | null>(null);
  const [selectedIssue, setSelectedIssue] = useState<any | null>(null);

  const [loading, setLoading] = useState(false);

  const [transitionError, setTransitionError] =
    useState<string | null>(null);

  const [revokedProjectId, setRevokedProjectId] =
    useState<string | null>(null);

  // Advanced filter states
  const [filterPriority, setFilterPriority] = useState("ALL");
  const [filterStatus, setFilterStatus] = useState("ALL");
  const [filterAssignee, setFilterAssignee] = useState("ALL");
  const [filterDueDate, setFilterDueDate] = useState("");
  const [projectMembers, setProjectMembers] = useState<any[]>([]);

  // Load project member profiles so assignee filters display names instead of raw IDs.
  useEffect(() => {
    let cancelled = false;
    if (!selectedProject?.id) {
      setProjectMembers([]);
      return;
    }

    axiosInstance
      .get(`/api/projects/${selectedProject.id}`)
      .then((res) => {
        if (cancelled) return;
        const members: any[] = [];
        if (res.data?.owner) members.push(res.data.owner);
        if (Array.isArray(res.data?.members)) {
          res.data.members.forEach((member: any) => {
            if (member?.id && !members.some((item) => String(item.id) === String(member.id))) {
              members.push(member);
            }
          });
        }
        setProjectMembers(members);
      })
      .catch((err) => {
        console.error("Failed to load project members for assignee filter", err);
        if (!cancelled) setProjectMembers([]);
      });

    return () => {
      cancelled = true;
    };
  }, [selectedProject?.id]);

  const revokedProjectIdRef = useRef<string | null>(null);
  const boardScrollRef = useRef<HTMLDivElement | null>(null);
  const touchStartRef = useRef<{ x: number; y: number; outsideBoard: boolean } | null>(null);

  const [isMounted, setIsMounted] = useState(false);

  useEffect(() => {
    setIsMounted(true);
  }, []);

  // Home key returns the page to the top without adding a floating control.
  useEffect(() => {
    const handleHomeKey = (event: KeyboardEvent) => {
      if (event.key !== "Home" || event.altKey || event.ctrlKey || event.metaKey) return;

      const target = event.target as HTMLElement | null;
      const tagName = target?.tagName?.toLowerCase();
      if (
        tagName === "input" ||
        tagName === "textarea" ||
        tagName === "select" ||
        target?.isContentEditable
      ) return;

      event.preventDefault();
      window.scrollTo({ top: 0, behavior: "smooth" });
      document.documentElement.scrollTo({ top: 0, behavior: "smooth" });
    };

    window.addEventListener("keydown", handleHomeKey);
    return () => window.removeEventListener("keydown", handleHomeKey);
  }, []);

  // Open issue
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

  // Close issue modal
  const closeModal = () => {
    setSelectedIssue(null);

    const params = new URLSearchParams(searchParams.toString());

    params.delete("selectedIssue");
    params.delete("issueId");

    const query = params.toString();

    router.replace(
      query ? `${pathname}?${query}` : pathname,
      { scroll: false }
    );
  };

  // Drag and drop sensors
  const sensors = useSensors(
    useSensor(PointerSensor, {
      activationConstraint: { distance: 5 },
    }),
    useSensor(KeyboardSensor)
  );

  // Fetch issues
  const fetchIssues = useCallback(async () => {
    if (!selectedProject?.id) return;

    if (
      revokedProjectIdRef.current === selectedProject.id
    ) {
      return;
    }

    try {
      setLoading(true);

      const res = await axiosInstance.get(
        `/api/issues/project/${selectedProject.id}`
      );

      if (
        revokedProjectIdRef.current === selectedProject.id
      ) {
        return;
      }

      setIssues(res.data || []);
    } catch (err) {
      console.error("Failed to load issues", err);
    } finally {
      setLoading(false);
    }
  }, [selectedProject?.id]);

  useEffect(() => {
    revokedProjectIdRef.current = null;
    setRevokedProjectId(null);
  }, [selectedProject?.id]);

  useEffect(() => {
    fetchIssues();
  }, [fetchIssues]);

  // Synchronize selected issue with URL
  useEffect(() => {
    const targetIssueId =
      searchParams.get("selectedIssue") ||
      searchParams.get("issueId");

    if (!targetIssueId) {
      setSelectedIssue(null);
      return;
    }

    const foundIssue = issues.find(
      (issue) =>
        String(issue.id) === String(targetIssueId)
    );

    if (foundIssue) {
      setSelectedIssue(foundIssue);
      return;
    }

    let cancelled = false;

    axiosInstance
      .get(
        `/api/issues/${encodeURIComponent(targetIssueId)}`
      )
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

  // WebSocket issue events. Normalize IDs and re-fetch the authoritative
  // issue after updates so every connected client receives the committed state.
  const handleIssueEvent = useCallback(
    (event: WebSocketEventPayload) => {
      const { eventType, payload } = event;
      if (!payload) return;

      const issueId = String(payload.id ?? payload.issueId ?? "");
      if (!issueId) return;

      if (eventType === "ISSUE_DELETED") {
        setIssues((prev) =>
          prev.filter((item) => String(item.id) !== issueId)
        );
        setSelectedIssue((prev: any) =>
          prev && String(prev.id) === issueId ? null : prev
        );
        return;
      }

      const applyIssue = (freshIssue: any) => {
        if (!freshIssue?.id) return;
        setIssues((prev) => {
          const exists = prev.some(
            (item) => String(item.id) === String(freshIssue.id)
          );
          return exists
            ? prev.map((item) =>
                String(item.id) === String(freshIssue.id)
                  ? { ...item, ...freshIssue }
                  : item
              )
            : [...prev, freshIssue];
        });
        setSelectedIssue((prev: any) =>
          prev && String(prev.id) === String(freshIssue.id)
            ? { ...prev, ...freshIssue }
            : prev
        );
      };

      if (
        eventType === "ISSUE_CREATED" ||
        eventType === "ISSUE_UPDATED" ||
        eventType === "ISSUE_STATUS_CHANGED"
      ) {
        if (eventType === "ISSUE_CREATED") {
          applyIssue(payload);
          return;
        }

        void axiosInstance
          .get(`/api/issues/${encodeURIComponent(issueId)}`)
          .then((response) => applyIssue(response.data))
          .catch((error) => {
            console.error(
              "[WebSocket] Failed to refresh issue after event; applying event payload",
              error
            );
            applyIssue(payload);
          });
      }
    },
    []
  );

  const handleSprintEvent = useCallback(
    (_event: WebSocketEventPayload) => {
      fetchIssues();
    },
    [fetchIssues]
  );

  const handleAccessRevoked = useCallback(
    (projectId: string) => {
      revokedProjectIdRef.current = projectId;

      setRevokedProjectId(projectId);
      setIssues([]);
      setSelectedIssue(null);
      setActiveIssue(null);
    },
    []
  );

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

  // Drag start
  const onDragStart = (event: DragStartEvent) => {
    const issue = issues.find(
      (i) => i.id === event.active.id
    );

    setActiveIssue(issue || null);
    setTransitionError(null);
  };

  // Drag end
  const onDragEnd = async (event: DragEndEvent) => {
    setActiveIssue(null);

    const { active, over } = event;

    if (!over) return;

    const issueId = active.id as string;

    let targetStatus: string | null = null;

    if (
      STATUS_COLUMNS.some((col) => col.id === over.id)
    ) {
      targetStatus = over.id as string;
    } else {
      const overIssue = issues.find(
        (i) => i.id === over.id
      );

      if (overIssue) {
        targetStatus = normalizeStatus(overIssue.status);
      }
    }

    if (
      !targetStatus ||
      !STATUS_COLUMNS.some(
        (col) => col.id === targetStatus
      )
    ) {
      return;
    }

    const issue = issues.find(
      (i) => i.id === issueId
    );

    if (
      !issue ||
      normalizeStatus(issue.status) === targetStatus
    ) {
      return;
    }

    const updatedIssue = {
      ...issue,
      status: targetStatus,
      updatedAt: new Date().toISOString(),
    };

    try {
      setIssues((prev) =>
        prev.map((i) =>
          i.id === issueId ? updatedIssue : i
        )
      );

      await axiosInstance.put(
        `/api/issues/${issueId}`,
        {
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
          dueDate: updatedIssue.dueDate ?? null,
        }
      );

      setTransitionError(null);

      fetchIssues();
    } catch (err: any) {
      console.error(
        "Failed to update issue status",
        err
      );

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

  // Add calculated properties
  const augmentedIssues = issues.map((issue) => {
    const normStatus = normalizeStatus(issue.status);

    const hasUnresolvedDeps =
      issue.dependencyIssueIds &&
      issue.dependencyIssueIds.length > 0 &&
      issue.dependencyIssueIds.some(
        (depId: string) => {
          const dep = issues.find(
            (i) => i.id === depId
          );

          return (
            !dep ||
            normalizeStatus(dep.status) !== "DONE"
          );
        }
      );

    return {
      ...issue,
      normalizedStatus: normStatus,
      isBlocked: Boolean(
        hasUnresolvedDeps && normStatus !== "DONE"
      ),
    };
  });

  // Dynamic priority options
  const priorityOptions = Array.from(
    new Set(
      augmentedIssues
        .map((issue) =>
          String(issue.priority || "").toUpperCase()
        )
        .filter(Boolean)
    )
  );

  // Dynamic assignee options
  const assigneeOptions = Array.from(
    new Map(
      augmentedIssues
        .filter(
          (issue) =>
            issue.assigneeId || issue.assignee?.id
        )
        .map((issue) => {
          const id = String(
            issue.assigneeId || issue.assignee?.id
          );

          const member = projectMembers.find(
            (item) => String(item.id) === id
          );
          const name =
            issue.assignee?.name ||
            issue.assigneeName ||
            member?.name ||
            member?.displayName ||
            member?.email ||
            issue.assignee?.email ||
            "Team member";

          return [id, { id, name }];
        })
    ).values()
  );

  if (!selectedProject) {
    return (
      <div className="flex h-full items-center justify-center px-4 text-center text-sm text-[#6B778C]">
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
      <div
        className="flex h-full min-h-0 min-w-0 flex-col"
        onTouchStartCapture={(event) => {
          const target = event.target as HTMLElement;
          const interactive = target.closest(
            "input, select, textarea, button, a, [role='button'], [contenteditable='true']"
          );
          const board = boardScrollRef.current;
          touchStartRef.current = {
            x: event.touches[0]?.clientX ?? 0,
            y: event.touches[0]?.clientY ?? 0,
            outsideBoard: Boolean(board && !board.contains(target) && !interactive),
          };
        }}
        onTouchEndCapture={(event) => {
          const start = touchStartRef.current;
          touchStartRef.current = null;
          if (!start?.outsideBoard || !boardScrollRef.current) return;

          const touch = event.changedTouches[0];
          if (!touch) return;
          const deltaX = touch.clientX - start.x;
          const deltaY = touch.clientY - start.y;

          // A clear horizontal swipe from the filters/presence area scrolls
          // the Kanban columns, while vertical gestures remain page scrolling.
          if (Math.abs(deltaX) > 45 && Math.abs(deltaX) > Math.abs(deltaY) * 1.25) {
            boardScrollRef.current.scrollBy({
              left: -deltaX,
              behavior: "smooth",
            });
          }
        }}
      >

        {/* Blocked Transition Error */}
        {transitionError && (
          <div className="mb-4 flex shrink-0 items-start justify-between gap-2 rounded-md border border-red-200 bg-red-50 p-3 text-sm text-red-800">
            <div className="flex min-w-0 items-start gap-2">
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />

              <span className="break-words font-medium">
                {transitionError}
              </span>
            </div>

            <button
              onClick={() => setTransitionError(null)}
              className="shrink-0 p-1 text-red-500 hover:text-red-700"
              aria-label="Dismiss error"
            >
              <X className="h-4 w-4" />
            </button>
          </div>
        )}

        {/* Advanced Issue Filters */}
        <div className="mb-3 flex shrink-0 flex-wrap items-center gap-2 rounded-lg border bg-white p-3">

          <select
            value={filterPriority}
            onChange={(e) =>
              setFilterPriority(e.target.value)
            }
            className="h-9 min-w-[120px] rounded-md border border-gray-300 bg-white px-2 text-sm"
            aria-label="Filter by priority"
          >
            <option value="ALL">All Priorities</option>

            {priorityOptions.map((priority) => (
              <option key={priority} value={priority}>
                {priority.replace(/_/g, " ")}
              </option>
            ))}
          </select>

          <select
            value={filterStatus}
            onChange={(e) =>
              setFilterStatus(e.target.value)
            }
            className="h-9 min-w-[120px] rounded-md border border-gray-300 bg-white px-2 text-sm"
            aria-label="Filter by status"
          >
            <option value="ALL">All Statuses</option>
            <option value="TODO">To Do</option>
            <option value="IN_PROGRESS">In Progress</option>
            <option value="DONE">Done</option>
          </select>

          <select
            value={filterAssignee}
            onChange={(e) =>
              setFilterAssignee(e.target.value)
            }
            className="h-9 min-w-[140px] max-w-full rounded-md border border-gray-300 bg-white px-2 text-sm"
            aria-label="Filter by assignee"
          >
            <option value="ALL">All Assignees</option>

            {assigneeOptions.map((assignee) => (
              <option
                key={assignee.id}
                value={assignee.id}
              >
                {assignee.name}
              </option>
            ))}
          </select>

          <input
            type="date"
            value={filterDueDate}
            onChange={(e) =>
              setFilterDueDate(e.target.value)
            }
            className="h-9 min-w-[140px] rounded-md border border-gray-300 bg-white px-2 text-sm"
            aria-label="Filter by due date"
            title="Filter by due date"
          />

          <button
            type="button"
            onClick={() => {
              setFilterPriority("ALL");
              setFilterStatus("ALL");
              setFilterAssignee("ALL");
              setFilterDueDate("");
            }}
            className="h-9 rounded-md px-3 text-sm font-medium text-[#0052CC] hover:bg-blue-50"
          >
            Clear Filters
          </button>
        </div>

        {/* Real-time status */}
        <div className="mb-3 flex shrink-0 flex-wrap items-center justify-between gap-2">
          <div className="flex min-w-0 flex-wrap items-center gap-2">

            {isAccessRevoked &&
            revokedProjectId === selectedProject?.id ? (
              <span className="inline-flex items-center gap-1.5 rounded-full border border-red-200 bg-red-50 px-2.5 py-0.5 text-xs font-medium text-red-700">
                Project access revoked
              </span>
            ) : isConnected ? (
              <span className="inline-flex items-center gap-1.5 rounded-full border border-emerald-200 bg-emerald-50 px-2.5 py-0.5 text-xs font-medium text-emerald-700">
                <span className="relative flex h-2 w-2">
                  <span className="absolute inline-flex h-full w-full animate-ping rounded-full bg-emerald-400 opacity-75"></span>

                  <span className="relative inline-flex h-2 w-2 rounded-full bg-emerald-500"></span>
                </span>

                Connected
              </span>
            ) : (
              <span className="inline-flex items-center gap-1.5 rounded-full border border-amber-200 bg-amber-50 px-2.5 py-0.5 text-xs font-medium text-amber-700">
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

        {/* Board */}
        {loading ? (
          <div className="flex h-full items-center justify-center text-sm text-[#6B778C]">
            Loading board...
          </div>
        ) : (
          <div
            ref={boardScrollRef}
            className="flex w-full min-h-0 min-w-0 flex-1 items-start gap-3 overflow-x-auto pb-4 [touch-action:pan-x_pan-y] sm:grid sm:grid-cols-3 sm:overflow-x-visible"
            onWheel={(event) => {
              // Let vertical wheel gestures scroll the whole page even when the
              // pointer is over a Kanban card/column. Keep horizontal gestures
              // available for moving across status columns.
              if (Math.abs(event.deltaY) > Math.abs(event.deltaX)) {
                event.preventDefault();
                window.scrollBy({ top: event.deltaY, behavior: "auto" });
              }
            }}
          >

            {STATUS_COLUMNS.map((column) => {
              const columnIssues = augmentedIssues
                .filter(
                  (issue) =>
                    issue.normalizedStatus === column.id
                )
                .filter(
                  (issue) =>
                    issue?.title
                      ?.toLowerCase()
                      .includes(searchQuery) ||
                    issue?.key
                      ?.toLowerCase()
                      .includes(searchQuery)
                )
                .filter((issue) => {
                  if (!onlyMyIssues) return true;

                  const assigneeId = String(
                    issue?.assigneeId ??
                    issue?.assignee?.id ??
                    ""
                  )
                    .trim()
                    .toLowerCase();

                  const currentUserId = String(
                    user?.id ?? ""
                  )
                    .trim()
                    .toLowerCase();

                  const currentUserEmail = String(
                    user?.email ?? ""
                  )
                    .trim()
                    .toLowerCase();

                  return (
                    assigneeId.length > 0 &&
                    (assigneeId === currentUserId ||
                      (currentUserEmail.length > 0 &&
                        assigneeId === currentUserEmail))
                  );
                })
                .filter((issue) => {
                  if (filterPriority === "ALL") {
                    return true;
                  }

                  return (
                    String(issue.priority || "").toUpperCase() ===
                    filterPriority
                  );
                })
                .filter((issue) => {
                  if (filterStatus === "ALL") {
                    return true;
                  }

                  return (
                    issue.normalizedStatus === filterStatus
                  );
                })
                .filter((issue) => {
                  if (filterAssignee === "ALL") {
                    return true;
                  }

                  const assigneeId = String(
                    issue.assigneeId ||
                    issue.assignee?.id ||
                    ""
                  );

                  return assigneeId === filterAssignee;
                })
                .filter((issue) => {
                  if (!filterDueDate) return true;

                  if (!issue.dueDate) return false;

                  return (
                    String(issue.dueDate).slice(0, 10) ===
                    filterDueDate
                  );
                })
                .sort((a, b) => {
                  if (recentlyUpdated) {
                    const aUpdatedAt =
                      Date.parse(a.updatedAt || "") || 0;

                    const bUpdatedAt =
                      Date.parse(b.updatedAt || "") || 0;

                    if (aUpdatedAt !== bUpdatedAt) {
                      return bUpdatedAt - aUpdatedAt;
                    }
                  }

                  const aOrder = Number(a.order) || 0;
                  const bOrder = Number(b.order) || 0;

                  return aOrder - bOrder;
                });

              return (
                <div
                  key={column.id}
                  className="w-[280px] min-w-[280px] shrink-0 sm:w-full sm:min-w-0 sm:shrink"
                >
                  <KanbanColumn
                    column={column}
                    issues={columnIssues}
                    onIssueClick={handleIssueClick}
                  />
                </div>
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

      {/* Drag Overlay */}
      {isMounted &&
        !loading &&
        createPortal(
          <DragOverlay
            dropAnimation={{
              sideEffects: defaultDropAnimationSideEffects({
                styles: {
                  active: { opacity: "0.5" },
                },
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

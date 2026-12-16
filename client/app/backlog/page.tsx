
"use client";

import { Avatar, AvatarFallback, AvatarImage } from "@/components/ui/avatar";
import { Button } from "@/components/ui/button";
import { useAuth } from "@/lib/AuthContext";
import axiosInstance from "@/lib/Axiosinstance";
import {
  CheckCircle2,
  ChevronDown,
  ChevronRight,
  Clock,
  Copy,
  LayoutDashboard,
  MoreHorizontal,
  Plus,
  Play,
  Search,
  Share2,
  Users,
} from "lucide-react";
import React, { useCallback, useEffect, useRef, useState } from "react";
import { useWebSocket, WebSocketEventPayload } from "@/lib/useWebSocket";
import IssueModel from "@/components/IssueModel";
import { useRouter } from "next/navigation";
import { formatMinutes } from "@/lib/timeUtils";
import ProjectPresence from "@/components/ProjectPresence";

const BacklogPage = () => {
  const { selectedProject, user } = useAuth();
  const router = useRouter();

  const [issues, setIssues] = useState<any[]>([]);
  const [sprints, setSprints] = useState<any[]>([]);
  const [sprintTotals, setSprintTotals] = useState<
    Record<string, { minutes: number | null; loading: boolean; error: string }>
  >({});
  const [sprintLoadError, setSprintLoadError] = useState("");
  const [isCreating, setIsCreating] = useState(false);
  const [newTitle, setNewTitle] = useState("");
  const [loading, setLoading] = useState(false);
  const [revokedProjectId, setRevokedProjectId] = useState<string | null>(null);
  const revokedProjectIdRef = useRef<string | null>(null);

  const [selectedIssue, setSelectedIssue] = useState<any | null>(null);
  const [backlogSearch, setBacklogSearch] = useState("");
  const [selectedSprintFilter, setSelectedSprintFilter] = useState("BACKLOG");
  const [sprintActionId, setSprintActionId] = useState<string | null>(null);
  const [showCreateSprint, setShowCreateSprint] = useState(false);
  const [newSprintName, setNewSprintName] = useState("");
  const [newSprintGoal, setNewSprintGoal] = useState("");
  const [creatingSprint, setCreatingSprint] = useState(false);
  const [createSprintError, setCreateSprintError] = useState("");

  const [copied, setCopied] = useState(false);
  const [showMenu, setShowMenu] = useState(false);
  const menuRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const handleClickOutside = (e: MouseEvent) => {
      if (menuRef.current && !menuRef.current.contains(e.target as Node)) {
        setShowMenu(false);
      }
    };

    if (showMenu) {
      document.addEventListener("mousedown", handleClickOutside);
    }

    return () => {
      document.removeEventListener("mousedown", handleClickOutside);
    };
  }, [showMenu]);

  const handleShareBacklog = async () => {
    try {
      const url = window.location.href;

      if (navigator?.clipboard?.writeText) {
        await navigator.clipboard.writeText(url);
      } else {
        const textArea = document.createElement("textarea");
        textArea.value = url;
        document.body.appendChild(textArea);
        textArea.select();
        document.execCommand("copy");
        document.body.removeChild(textArea);
      }

      setCopied(true);
      setTimeout(() => setCopied(false), 2500);
    } catch (err) {
      console.error("Failed to copy backlog url", err);
    }
  };

  const fetchData = useCallback(async () => {
    if (!selectedProject?.id) return;
    if (revokedProjectIdRef.current === selectedProject.id) return;

    try {
      setLoading(true);

      const issuesRes = await axiosInstance.get(
        `/api/issues/project/${selectedProject.id}`
      );

      const sprintRes = await axiosInstance.get(
        `/api/sprints/project/${selectedProject.id}`
      );

      if (revokedProjectIdRef.current === selectedProject.id) return;

      const sprintList = sprintRes.data || [];

      setIssues(issuesRes.data || []);
      setSprints(sprintList);
      setSprintLoadError("");

      const loadingTotals = Object.fromEntries(
        sprintList.map((sprint: any) => [
          sprint.id,
          { minutes: null, loading: true, error: "" },
        ])
      );

      setSprintTotals(loadingTotals);

      const results = await Promise.all(
        sprintList.map(async (sprint: any) => {
          try {
            const response = await axiosInstance.get(
              `/api/sprints/${sprint.id}/time-tracking`
            );

            return {
              id: sprint.id,
              minutes: response.data.totalLoggedMinutes as number,
              error: "",
            };
          } catch (error: any) {
            return {
              id: sprint.id,
              minutes: null,
              error:
                error.response?.data?.message ||
                "Unable to load sprint logged time.",
            };
          }
        })
      );

      if (revokedProjectIdRef.current === selectedProject.id) return;

      setSprintTotals(
        Object.fromEntries(
          results.map((result) => [
            result.id,
            {
              minutes: result.minutes,
              loading: false,
              error: result.error,
            },
          ])
        )
      );
    } catch (err) {
      console.error("Failed to load backlog", err);
      setSprintLoadError("Unable to load sprint time tracking.");
    } finally {
      setLoading(false);
    }
  }, [selectedProject?.id]);

  const handleSprintAction = async (sprint: any, action: "start" | "complete") => {
    if (!sprint?.id || sprintActionId) return;
    const actionLabel = action === "start" ? "start" : "complete";
    const confirmed = window.confirm(
      action === "start"
        ? `Start sprint "${sprint.name || "Sprint"}" and notify project participants?`
        : `Complete sprint "${sprint.name || "Sprint"}" and notify project participants?`
    );
    if (!confirmed) return;
    try {
      setSprintActionId(sprint.id);
      await axiosInstance.put(`/api/sprints/${sprint.id}/${actionLabel}`);
      await fetchData();
    } catch (error: any) {
      window.alert(error.response?.data?.message || `Unable to ${actionLabel} sprint. Please try again.`);
    } finally {
      setSprintActionId(null);
    }
  };

  useEffect(() => {
    revokedProjectIdRef.current = null;
    setRevokedProjectId(null);
  }, [selectedProject?.id]);

  useEffect(() => {
    fetchData();
  }, [fetchData]);

  const handleIssueEvent = useCallback(
    (event: WebSocketEventPayload) => {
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

        setIssues((prev) => prev.filter((i) => i.id !== deletedId));

        setSelectedIssue((prev: any) =>
          prev?.id === deletedId ? null : prev
        );
      }

      fetchData();
    },
    [fetchData]
  );

  const handleSprintEvent = useCallback(
    (_event: WebSocketEventPayload) => {
      fetchData();
    },
    [fetchData]
  );

  const handleAccessRevoked = useCallback((projectId: string) => {
    revokedProjectIdRef.current = projectId;
    setRevokedProjectId(projectId);
    setIssues([]);
    setSprints([]);
    setSprintTotals({});
    setSelectedIssue(null);
    setLoading(false);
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
    onReconnect: fetchData,
    onAccessRevoked: handleAccessRevoked,
  });

  const createIssue = async () => {
    if (!newTitle.trim() || !selectedProject || !user) return;

    try {
      await axiosInstance.post("/api/issues", {
        title: newTitle,
        projectId: selectedProject.id,
        status: "TODO",
        priority: "MEDIUM",
        type: "TASK",
        reporterId: user.id,
        sprintId: null,
      });

      setNewTitle("");
      setIsCreating(false);
      fetchData();
    } catch (err) {
      console.error("Failed to create issue", err);
    }
  };

  const createSprint = async () => {
    if (!selectedProject?.id || !newSprintName.trim() || creatingSprint) return;

    try {
      setCreatingSprint(true);
      setCreateSprintError("");
      await axiosInstance.post("/api/sprints", {
        name: newSprintName.trim(),
        goal: newSprintGoal.trim(),
        projectId: selectedProject.id,
      });
      setNewSprintName("");
      setNewSprintGoal("");
      setShowCreateSprint(false);
      await fetchData();
    } catch (error: any) {
      setCreateSprintError(
        error.response?.data?.message || "Unable to create sprint. Please try again."
      );
    } finally {
      setCreatingSprint(false);
    }
  };

  const sprintFilteredIssues =
    selectedSprintFilter === "BACKLOG"
      ? issues.filter((issue) => !issue.sprintId)
      : selectedSprintFilter === "ALL"
        ? issues
        : issues.filter((issue) => issue.sprintId === selectedSprintFilter);
  const normalizedBacklogSearch = backlogSearch.trim().toLowerCase();
  const filteredBacklogIssues = normalizedBacklogSearch
    ? sprintFilteredIssues.filter((issue) =>
        [
          issue.key,
          issue.title,
          issue.priority,
          issue.assignee?.name,
          issue.reporter?.name,
        ]
          .filter(Boolean)
          .some((value) =>
            String(value).toLowerCase().includes(normalizedBacklogSearch)
          )
      )
    : sprintFilteredIssues;
  const selectedSprintName =
    sprints.find((sprint) => sprint.id === selectedSprintFilter)?.name;
  const issueListTitle =
    selectedSprintFilter === "BACKLOG"
      ? "Backlog"
      : selectedSprintFilter === "ALL"
        ? "All Issues"
        : selectedSprintName || "Sprint Issues";

  if (loading && issues.length === 0) {
    return (
      <div className="flex h-full min-h-[200px] items-center justify-center px-4 text-center text-sm text-[#6B778C]">
        Loading backlog…
      </div>
    );
  }

  return (
    <div className="flex h-dvh min-h-0 min-w-0 flex-col overflow-hidden p-3 sm:p-4 lg:p-6 md:h-auto md:min-h-screen">
      {/* Breadcrumb and Header */}
      <div className="mb-4 flex shrink-0 flex-col gap-3 sm:mb-6 sm:gap-4">
        <div className="flex min-w-0 items-center gap-2 overflow-x-auto whitespace-nowrap text-xs text-[#5E6C84] sm:text-sm">
          <span>Projects</span>
          <ChevronRight className="h-4 w-4 shrink-0" />
          <span className="max-w-[140px] truncate sm:max-w-none">
            {selectedProject?.name || "Platform Services"}
          </span>
          <ChevronRight className="h-4 w-4 shrink-0" />
          <span>Backlog</span>
        </div>

        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div className="flex min-w-0 flex-wrap items-center gap-2 sm:gap-3">
            <h1 className="text-xl font-semibold text-[#172B4D] sm:text-2xl">
              Backlog
            </h1>

            {isAccessRevoked && revokedProjectId === selectedProject?.id ? (
              <span className="inline-flex items-center rounded-full border border-red-200 bg-red-50 px-2.5 py-1 text-xs font-medium text-red-700">
                Project access revoked
              </span>
            ) : isConnected ? (
              <span className="inline-flex items-center gap-1.5 rounded-full border border-emerald-200 bg-emerald-50 px-2.5 py-1 text-xs font-medium text-emerald-700">
                <span className="relative flex h-2 w-2">
                  <span className="absolute inline-flex h-full w-full animate-ping rounded-full bg-emerald-400 opacity-75" />
                  <span className="relative inline-flex h-2 w-2 rounded-full bg-emerald-500" />
                </span>
                Connected
              </span>
            ) : (
              <span className="inline-flex items-center gap-1.5 rounded-full border border-amber-200 bg-amber-50 px-2.5 py-1 text-xs font-medium text-amber-700">
                <span className="h-1.5 w-1.5 rounded-full bg-amber-400" />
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

          <div className="flex w-full items-center gap-2 sm:w-auto">
            <Button
              variant="outline"
              size="sm"
              onClick={handleShareBacklog}
              className="h-9 flex-1 gap-1.5 border-[#DFE1E6] px-2.5 text-xs text-[#42526E] hover:bg-gray-100 sm:flex-none"
              title="Share backlog URL"
            >
              {copied ? (
                <>
                  <CheckCircle2 className="h-3.5 w-3.5 text-green-600" />
                  <span className="font-medium text-green-700">Copied!</span>
                </>
              ) : (
                <>
                  <Share2 className="h-3.5 w-3.5" />
                  <span>Share</span>
                </>
              )}
            </Button>

            <div className="relative" ref={menuRef}>
              <Button
                variant="outline"
                size="icon"
                onClick={() => setShowMenu((prev) => !prev)}
                className="h-9 w-9 shrink-0 border-[#DFE1E6] text-[#42526E] hover:bg-gray-100"
                title="Backlog options"
              >
                <MoreHorizontal className="h-4 w-4" />
              </Button>

              {showMenu && (
                <div className="absolute right-0 z-50 mt-1 w-48 rounded-md border border-[#DFE1E6] bg-white py-1 shadow-lg ring-1 ring-black ring-opacity-5">
                  <button
                    onClick={() => {
                      setShowMenu(false);
                      handleShareBacklog();
                    }}
                    className="flex w-full items-center px-4 py-2 text-left text-xs text-[#172B4D] hover:bg-gray-100"
                  >
                    <Copy className="mr-2 h-3.5 w-3.5 text-[#5E6C84]" />
                    <span>Copy Backlog Link</span>
                  </button>

                  <button
                    onClick={() => {
                      setShowMenu(false);
                      router.push("/");
                    }}
                    className="flex w-full items-center px-4 py-2 text-left text-xs text-[#172B4D] hover:bg-gray-100"
                  >
                    <LayoutDashboard className="mr-2 h-3.5 w-3.5 text-[#0052CC]" />
                    <span>Kanban Board</span>
                  </button>

                  <button
                    onClick={() => {
                      setShowMenu(false);
                      router.push("/team");
                    }}
                    className="flex w-full items-center px-4 py-2 text-left text-xs text-[#172B4D] hover:bg-gray-100"
                  >
                    <Users className="mr-2 h-3.5 w-3.5 text-[#0052CC]" />
                    <span>Team Management</span>
                  </button>
                </div>
              )}
            </div>
          </div>
        </div>
      </div>

      {/* Scrollable Content */}
      <div className="min-h-0 flex-1 space-y-5 overflow-y-auto overscroll-contain pr-1 [touch-action:pan-y] sm:space-y-6 sm:pr-2">
        {/* Sprint Time Tracking */}
        <section className="overflow-hidden rounded-md border border-[#DFE1E6] bg-white">
          <div className="flex items-center justify-between gap-3 border-b bg-[#F4F5F7] p-3">
            <div className="flex items-center gap-2">
              <Clock className="h-4 w-4 shrink-0 text-[#0052CC]" />
              <h2 className="text-sm font-semibold text-[#172B4D]">
                Sprint logged time
              </h2>
            </div>
            <Button
              size="sm"
              onClick={() => {
                setShowCreateSprint((prev) => !prev);
                setCreateSprintError("");
              }}
              className="h-8 shrink-0 gap-1.5 px-3 text-xs"
            >
              <Plus className="h-3.5 w-3.5" />
              Create Sprint
            </Button>
          </div>

          {showCreateSprint && (
            <form
              onSubmit={(event) => {
                event.preventDefault();
                createSprint();
              }}
              className="grid gap-2 border-b border-[#DFE1E6] bg-white p-3 sm:grid-cols-[1fr_1fr_auto]"
            >
              <input
                value={newSprintName}
                onChange={(event) => setNewSprintName(event.target.value)}
                placeholder="Sprint name"
                aria-label="Sprint name"
                maxLength={100}
                required
                className="h-9 min-w-0 rounded-md border border-[#DFE1E6] px-3 text-sm text-[#172B4D] outline-none focus:border-[#4C9AFF] focus:ring-2 focus:ring-[#4C9AFF]/20"
              />
              <input
                value={newSprintGoal}
                onChange={(event) => setNewSprintGoal(event.target.value)}
                placeholder="Sprint goal (optional)"
                aria-label="Sprint goal"
                maxLength={500}
                className="h-9 min-w-0 rounded-md border border-[#DFE1E6] px-3 text-sm text-[#172B4D] outline-none focus:border-[#4C9AFF] focus:ring-2 focus:ring-[#4C9AFF]/20"
              />
              <Button type="submit" size="sm" disabled={creatingSprint || !newSprintName.trim()} className="h-9">
                {creatingSprint ? "Creating…" : "Create"}
              </Button>
              {createSprintError && (
                <p role="alert" className="text-xs text-red-700 sm:col-span-3">
                  {createSprintError}
                </p>
              )}
            </form>
          )}

          {sprintLoadError ? (
            <p className="break-words p-3 text-xs text-red-700">
              {sprintLoadError}
            </p>
          ) : sprints.length > 0 ? (
            <div className="divide-y">
              {sprints.map((sprint) => {
                const total = sprintTotals[sprint.id];

                return (
                  <div key={sprint.id} className="flex flex-col gap-2 px-3 py-3 text-sm sm:flex-row sm:items-center sm:justify-between sm:gap-3">
                    <div className="flex min-w-0 flex-wrap items-center gap-2">
                      <span className="min-w-0 break-words text-[#42526E]">{sprint.name || "Sprint"}</span>
                      <span className={`rounded-full px-2 py-0.5 text-[10px] font-semibold ${sprint.status === "ACTIVE" ? "bg-emerald-100 text-emerald-700" : sprint.status === "COMPLETED" ? "bg-slate-100 text-slate-600" : "bg-amber-100 text-amber-700"}`}>
                        {sprint.status || "PLANNED"}
                      </span>
                    </div>
                    <div className="flex flex-wrap items-center gap-2">
                      {total?.loading || !total ? (
                        <span className="text-xs text-[#6B778C]">Loading time…</span>
                      ) : total.error ? (
                        <span className="break-words text-xs text-red-700" role="status">{total.error}</span>
                      ) : (
                        <span className="text-xs font-semibold text-[#172B4D]">{formatMinutes(total.minutes)}</span>
                      )}
                      {sprint.status !== "COMPLETED" && (
                        <Button size="sm" variant={sprint.status === "ACTIVE" ? "outline" : "default"} disabled={sprintActionId !== null}
                          onClick={() => handleSprintAction(sprint, sprint.status === "ACTIVE" ? "complete" : "start")}
                          className="h-8 gap-1.5 px-3 text-xs">
                          {sprintActionId === sprint.id ? "Saving…" : sprint.status === "ACTIVE" ? "Complete Sprint" : <><Play className="h-3.5 w-3.5" />Start Sprint</>}
                        </Button>
                      )}
                    </div>
                  </div>
                );
              })}
            </div>
          ) : (
            <p className="p-3 text-xs text-[#6B778C]">
              No sprints are available for this project.
            </p>
          )}
        </section>

        {/* Backlog Section */}
        <section className="min-w-0">
          <div className="mb-2 flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between">
            <SectionHeader title={issueListTitle} count={filteredBacklogIssues.length} />
            <div className="flex w-full flex-col gap-2 sm:w-auto sm:flex-row sm:items-center">
              <label className="flex h-9 items-center gap-2 rounded-md border border-[#DFE1E6] bg-white px-3 text-xs text-[#42526E] focus-within:border-[#4C9AFF] focus-within:ring-2 focus-within:ring-[#4C9AFF]/20">
                <span className="shrink-0 font-medium">Sprint</span>
                <select
                  value={selectedSprintFilter}
                  onChange={(e) => setSelectedSprintFilter(e.target.value)}
                  aria-label="Filter issues by sprint"
                  className="min-w-0 flex-1 cursor-pointer bg-transparent text-sm text-[#172B4D] outline-none sm:max-w-[190px]"
                >
                  <option value="BACKLOG">Backlog only</option>
                  <option value="ALL">All issues</option>
                  {sprints.map((sprint) => (
                    <option key={sprint.id} value={sprint.id}>
                      {sprint.name || "Untitled sprint"}
                    </option>
                  ))}
                </select>
              </label>
              <div className="relative w-full sm:max-w-xs">
              <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-[#6B778C]" />
              <input
                type="search"
                value={backlogSearch}
                onChange={(e) => setBacklogSearch(e.target.value)}
                placeholder="Search backlog issues..."
                aria-label="Search backlog issues"
                className="h-9 w-full rounded-md border border-[#DFE1E6] bg-white pl-9 pr-3 text-sm text-[#172B4D] outline-none transition-colors placeholder:text-[#8993A4] focus:border-[#4C9AFF] focus:ring-2 focus:ring-[#4C9AFF]/20"
              />
              </div>
            </div>
          </div>

          <div className="divide-y rounded-b-md border border-t-0 bg-white">
            {filteredBacklogIssues.map((issue) => (
              <BacklogItem
                key={issue.id}
                issue={issue}
                onClick={() => setSelectedIssue(issue)}
              />
            ))}

            {normalizedBacklogSearch && filteredBacklogIssues.length === 0 && (
              <p className="p-4 text-center text-sm text-[#6B778C]">
                No backlog issues match “{backlogSearch}”.
              </p>
            )}

            {isCreating ? (
              <form
                className="p-2"
                onSubmit={(e) => {
                  e.preventDefault();
                  createIssue();
                }}
              >
                <input
                  autoFocus
                  placeholder="What needs to be done?"
                  className="w-full rounded border-2 border-[#0052CC] p-2 text-sm focus:outline-none"
                  value={newTitle}
                  onChange={(e) => setNewTitle(e.target.value)}
                  onBlur={() => !newTitle && setIsCreating(false)}
                />
              </form>
            ) : (
              <CreateIssueRow onClick={() => setIsCreating(true)} />
            )}
          </div>
        </section>
      </div>

      {/* Issue Details Modal */}
      <IssueModel
        issue={selectedIssue}
        isOpen={!!selectedIssue}
        onClose={() => setSelectedIssue(null)}
        onUpdate={fetchData}
      />
    </div>
  );
};

const SectionHeader = ({ title, count }: any) => (
  <div className="flex items-center justify-between rounded-t-md border-b bg-[#F4F5F7] p-3">
    <div className="flex min-w-0 items-center gap-2">
      <ChevronDown className="h-4 w-4 shrink-0" />
      <span className="font-semibold text-sm">{title}</span>
      <span className="ml-1 text-xs text-[#5E6C84]">
        {count} issues
      </span>
    </div>
  </div>
);

const CreateIssueRow = ({ onClick }: any) => (
  <div
    className="cursor-pointer p-3 transition-colors hover:bg-[#F4F5F7]"
    onClick={onClick}
  >
    <div className="flex items-center gap-2 text-sm text-[#5E6C84]">
      <Plus className="h-4 w-4 shrink-0 text-[#0052CC]" />
      <span className="font-medium text-[#0052CC]">Create issue</span>
    </div>
  </div>
);

const BacklogItem = ({ issue, onClick }: any) => {
  const priorityMap = {
    HIGH: "text-red-500",
    MEDIUM: "text-orange-500",
    LOW: "text-blue-500",
  };

  const priorityColor =
    priorityMap[issue.priority as keyof typeof priorityMap] ||
    "text-gray-500";

  return (
    <div
      onClick={onClick}
      className="group flex min-w-0 cursor-pointer items-center justify-between gap-2 p-3 transition-colors hover:bg-[#F4F5F7] sm:gap-4"
      title="Click to view and edit details"
    >
      <div className="flex min-w-0 flex-1 items-center gap-2 sm:gap-3">
        <div className="h-3 w-3 shrink-0 rounded-full bg-[#0052CC]" />

        <span className="shrink-0 text-xs font-semibold text-[#5E6C84] sm:text-sm">
          {issue.key}
        </span>

        <span className="min-w-0 truncate text-sm text-[#172B4D] transition-colors group-hover:text-[#0052CC]">
          {issue.title}
        </span>
      </div>

      <div className="flex shrink-0 items-center gap-2 sm:gap-4">
        <span className={`text-[10px] font-bold sm:text-xs ${priorityColor}`}>
          {issue.priority}
        </span>

        <Avatar className="h-6 w-6">
          <AvatarImage src={issue.assignee?.avatar} />
          <AvatarFallback className="text-[10px]">
            {issue.assignee?.name?.[0] || "U"}
          </AvatarFallback>
        </Avatar>
      </div>
    </div>
  );
};

export default BacklogPage;

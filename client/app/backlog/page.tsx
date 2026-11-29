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

  // Selected issue for IssueModel details
  const [selectedIssue, setSelectedIssue] = useState<any | null>(null);

  // Share & More Menu state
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

  /* =====================
     Fetch backlog data
  ===================== */
  const fetchData = useCallback(async () => {
    if (!selectedProject?.id) return;
    if (revokedProjectIdRef.current === selectedProject.id) return;

    try {
      setLoading(true);
      const issuesRes = await axiosInstance.get(
        `/api/issues/project/${selectedProject.id}`,
      );
      const sprintRes = await axiosInstance.get(
        `/api/sprints/project/${selectedProject.id}`,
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
            { minutes: result.minutes, loading: false, error: result.error },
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

  useEffect(() => {
    revokedProjectIdRef.current = null;
    setRevokedProjectId(null);
  }, [selectedProject?.id]);

  useEffect(() => {
    fetchData();
  }, [fetchData]);

  /* =====================
     WebSocket Real-time Sync
  ===================== */
  const handleIssueEvent = useCallback((event: WebSocketEventPayload) => {
    const { eventType, payload } = event;
    if (!payload) return;

    if (eventType === "ISSUE_CREATED") {
      setIssues((prev) => {
        if (prev.some((i) => i.id === payload.id)) {
          return prev.map((i) => (i.id === payload.id ? { ...i, ...payload } : i));
        }
        return [...prev, payload];
      });
    } else if (
      eventType === "ISSUE_UPDATED" ||
      eventType === "ISSUE_STATUS_CHANGED"
    ) {
      setIssues((prev) =>
        prev.map((i) => (i.id === payload.id ? { ...i, ...payload } : i))
      );
      setSelectedIssue((prev: any) =>
        prev?.id === payload.id ? { ...prev, ...payload } : prev
      );
    } else if (eventType === "ISSUE_DELETED") {
      const deletedId = payload.id || payload.issueId;
      setIssues((prev) => prev.filter((i) => i.id !== deletedId));
      setSelectedIssue((prev: any) => (prev?.id === deletedId ? null : prev));
    }
    fetchData();
  }, [fetchData]);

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

  /* =====================
     Create backlog issue
  ===================== */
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
        sprintId: null, // BACKLOG
      });

      setNewTitle("");
      setIsCreating(false);
      fetchData();
    } catch (err) {
      console.error("Failed to create issue", err);
    }
  };

  const backlogIssues = issues.filter((i) => !i.sprintId);

  if (loading && issues.length === 0) {
    return (
      <div className="flex h-full items-center justify-center text-sm text-[#6B778C]">
        Loading backlog…
      </div>
    );
  }

  return (
    <div className="flex h-full flex-col p-6 overflow-hidden">
      {/* Breadcrumb */}
      <div className="mb-6 flex flex-col gap-4">
        <div className="flex items-center gap-2 text-sm text-[#5E6C84]">
          <span>Projects</span>
          <ChevronRight className="h-4 w-4" />
          <span>{selectedProject?.name || "Platform Services"}</span>
          <ChevronRight className="h-4 w-4" />
          <span>Backlog</span>
        </div>

        <div className="flex items-center justify-between">
          <div className="flex items-center gap-3">
            <h1 className="text-2xl font-semibold text-[#172B4D]">Backlog</h1>
            {isAccessRevoked && revokedProjectId === selectedProject?.id ? (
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
          <div className="flex items-center gap-2">
            <Button
              variant="outline"
              size="sm"
              onClick={handleShareBacklog}
              className="h-8 px-2.5 text-xs text-[#42526E] border-[#DFE1E6] hover:bg-gray-100 flex items-center gap-1.5"
              title="Share backlog URL"
            >
              {copied ? (
                <>
                  <CheckCircle2 className="h-3.5 w-3.5 text-green-600" />
                  <span className="text-green-700 font-medium">Copied!</span>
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
                className="h-8 w-8 text-[#42526E] border-[#DFE1E6] hover:bg-gray-100"
                title="Backlog options"
              >
                <MoreHorizontal className="h-4 w-4" />
              </Button>

              {showMenu && (
                <div className="absolute right-0 mt-1 w-48 rounded-md bg-white py-1 shadow-lg ring-1 ring-black ring-opacity-5 z-50 border border-[#DFE1E6]">
                  <button
                    onClick={() => {
                      setShowMenu(false);
                      handleShareBacklog();
                    }}
                    className="flex w-full items-center px-4 py-2 text-xs text-[#172B4D] hover:bg-gray-100"
                  >
                    <Copy className="mr-2 h-3.5 w-3.5 text-[#5E6C84]" />
                    <span>Copy Backlog Link</span>
                  </button>
                  <button
                    onClick={() => {
                      setShowMenu(false);
                      router.push("/");
                    }}
                    className="flex w-full items-center px-4 py-2 text-xs text-[#172B4D] hover:bg-gray-100"
                  >
                    <LayoutDashboard className="mr-2 h-3.5 w-3.5 text-[#0052CC]" />
                    <span>Kanban Board</span>
                  </button>
                  <button
                    onClick={() => {
                      setShowMenu(false);
                      router.push("/team");
                    }}
                    className="flex w-full items-center px-4 py-2 text-xs text-[#172B4D] hover:bg-gray-100"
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

      <div className="flex-1 overflow-y-auto space-y-6 pr-2">
        <section className="rounded-md border border-[#DFE1E6] bg-white">
          <div className="flex items-center gap-2 border-b bg-[#F4F5F7] p-3">
            <Clock className="h-4 w-4 text-[#0052CC]" />
            <h2 className="font-semibold text-sm text-[#172B4D]">
              Sprint logged time
            </h2>
          </div>
          {sprintLoadError ? (
            <p className="p-3 text-xs text-red-700">{sprintLoadError}</p>
          ) : sprints.length > 0 ? (
            <div className="divide-y">
              {sprints.map((sprint) => {
                const total = sprintTotals[sprint.id];
                return (
                  <div
                    key={sprint.id}
                    className="flex items-center justify-between px-3 py-2.5 text-sm"
                  >
                    <span className="text-[#42526E]">
                      {sprint.name || "Sprint"}
                    </span>
                    {total?.loading || !total ? (
                      <span className="text-xs text-[#6B778C]">
                        Loading…
                      </span>
                    ) : total.error ? (
                      <span className="text-xs text-red-700" role="status">
                        {total.error}
                      </span>
                    ) : (
                      <span className="text-xs font-semibold text-[#172B4D]">
                        {formatMinutes(total.minutes)}
                      </span>
                    )}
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
        <section>
          <SectionHeader title="Backlog" count={backlogIssues.length} />

          <div className="border border-t-0 rounded-b-md divide-y bg-white">
            {backlogIssues.map((issue) => (
              <BacklogItem
                key={issue.id}
                issue={issue}
                onClick={() => setSelectedIssue(issue)}
              />
            ))}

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
                  className="w-full p-2 border-2 border-[#0052CC] rounded text-sm focus:outline-none"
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
  <div className="flex items-center justify-between bg-[#F4F5F7] p-3 rounded-t-md border-b">
    <div className="flex items-center gap-2">
      <ChevronDown className="h-4 w-4" />
      <span className="font-semibold">{title}</span>
      <span className="text-xs ml-2 text-[#5E6C84]">{count} issues</span>
    </div>
  </div>
);

const CreateIssueRow = ({ onClick }: any) => (
  <div
    className="p-3 hover:bg-[#F4F5F7] cursor-pointer transition-colors"
    onClick={onClick}
  >
    <div className="flex items-center gap-2 text-sm text-[#5E6C84]">
      <Plus className="h-4 w-4 text-[#0052CC]" />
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
    priorityMap[issue.priority as keyof typeof priorityMap] || "text-gray-500";

  return (
    <div
      onClick={onClick}
      className="flex items-center justify-between p-3 hover:bg-[#F4F5F7] cursor-pointer transition-colors group"
      title="Click to view and edit details"
    >
      <div className="flex items-center gap-3 min-w-0">
        <div className="h-3 w-3 rounded-full bg-[#0052CC]" />
        <span className="text-sm font-semibold text-[#5E6C84]">
          {issue.key}
        </span>
        <span className="text-sm text-[#172B4D] truncate group-hover:text-[#0052CC] transition-colors">
          {issue.title}
        </span>
      </div>

      <div className="flex items-center gap-4">
        <span className={`text-xs font-bold ${priorityColor}`}>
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

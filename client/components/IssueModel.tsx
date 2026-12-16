"use client";

import React, { useEffect, useRef, useState } from "react";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from "./ui/dialog";
import { Button } from "./ui/button";
import {
  AlertCircle,
  AlertTriangle,
  CheckCircle2,
  ChevronDown,
  Clock,
  Copy,
  Download,
  File,
  FileText,
  GitBranch,
  History,
  Image,
  Link2,
  MoreHorizontal,
  Paperclip,
  Pencil,
  Plus,
  Share2,
  Trash2,
  X,
} from "lucide-react";
import { Avatar, AvatarFallback, AvatarImage } from "./ui/avatar";
import { Textarea } from "./ui/textarea";
import { Input } from "./ui/input";
import { Badge } from "./ui/badge";
import axiosInstance from "@/lib/Axiosinstance";
import { useAuth } from "@/lib/AuthContext";
import { formatMinutes, parseTimeToMinutes, validateTimeInput } from "@/lib/timeUtils";

const priorityLabels: Record<string, string> = {
  HIGH: "High",
  MEDIUM: "Medium",
  LOW: "Low",
};

const typeIcons: Record<string, string> = {
  BUG: "🐛",
  TASK: "📋",
  STORY: "📖",
  SUBTASK: "↳",
};

const getTodayDate = () => {
  const date = new Date();
  date.setMinutes(date.getMinutes() - date.getTimezoneOffset());
  return date.toISOString().slice(0, 10);
};

const getDueDateStatus = (dueDate?: string, status?: string) => {
  if (!dueDate) return null;
  if (status?.trim().toUpperCase() === "DONE" || status?.trim().toUpperCase() === "COMPLETED") return "Completed";

  const today = getTodayDate();
  const soonDate = new Date(`${today}T00:00:00`);
  soonDate.setDate(soonDate.getDate() + 3);

  const soon = [
    soonDate.getFullYear(),
    String(soonDate.getMonth() + 1).padStart(2, "0"),
    String(soonDate.getDate()).padStart(2, "0"),
  ].join("-");

  if (dueDate < today) return "Overdue";
  if (dueDate === today) return "Due Today";
  if (dueDate <= soon) return "Due Soon";

  return "On Track";
};

const formatFileSize = (bytes: number) => {
  if (!bytes || bytes === 0) return "0 B";
  const k = 1024;
  const sizes = ["B", "KB", "MB", "GB"];
  const i = Math.floor(Math.log(bytes) / Math.log(k));
  return `${parseFloat((bytes / Math.pow(k, i)).toFixed(1))} ${sizes[i]}`;
};

const getFileIcon = (fileType?: string, fileName?: string) => {
  const name = (fileName || "").toLowerCase();
  const type = (fileType || "").toLowerCase();
  if (type.startsWith("image/") || name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg")) {
    return <Image className="h-4 w-4 text-blue-500 flex-shrink-0" />;
  }
  if (name.endsWith(".pdf") || type.includes("pdf")) {
    return <FileText className="h-4 w-4 text-red-500 flex-shrink-0" />;
  }
  if (name.endsWith(".docx") || type.includes("word") || type.includes("officedocument")) {
    return <FileText className="h-4 w-4 text-blue-700 flex-shrink-0" />;
  }
  return <File className="h-4 w-4 text-gray-500 flex-shrink-0" />;
};

interface IssueModelProps {
  issue: any;
  isOpen: boolean;
  onClose: () => void;
  onUpdate?: () => void;
}

const IssueModel: React.FC<IssueModelProps> = ({
  issue,
  isOpen,
  onClose,
  onUpdate,
}) => {
  const { user, selectedProject } = useAuth();

  const [localIssue, setLocalIssue] = useState<any>(null);
  const [isEditingTitleAndDesc, setIsEditingTitleAndDesc] = useState(false);
  const [isSavingEdit, setIsSavingEdit] = useState(false);

  // Keep the open issue dialog in sync with project WebSocket updates.
  // Do not overwrite a user's in-progress title/description edit.
  useEffect(() => {
    if (!isOpen || !issue?.id || isEditingTitleAndDesc || isSavingEdit) {
      return;
    }

    setLocalIssue((current: any) => {
      if (!current || String(current.id) !== String(issue.id)) {
        return current;
      }

      const currentUpdatedAt = current.updatedAt
        ? new Date(current.updatedAt).getTime()
        : 0;
      const incomingUpdatedAt = issue.updatedAt
        ? new Date(issue.updatedAt).getTime()
        : 0;

      if (incomingUpdatedAt < currentUpdatedAt) {
        return current;
      }

      return { ...current, ...issue };
    });

    if (issue.updatedAt) {
      setEditTitle(issue.title || "");
      setEditDescription(issue.description || "");
      setEditDueDate(issue.dueDate || "");
    }
  }, [issue, isOpen, isEditingTitleAndDesc, isSavingEdit]);
  const [assignee, setAssignee] = useState<any>(null);
  const [commentText, setCommentText] = useState("");
  const [loading, setLoading] = useState(false);
  const [actionError, setActionError] = useState("");

  // Subtasks State
  const [subtasks, setSubtasks] = useState<any[]>([]);
  const [newSubtaskTitle, setNewSubtaskTitle] = useState("");
  const [isAddingSubtask, setIsAddingSubtask] = useState(false);
  const [parentIssue, setParentIssue] = useState<any>(null);

  // Dependencies State
  const [dependencies, setDependencies] = useState<any[]>([]);
  const [dependents, setDependents] = useState<any[]>([]);
  const [availableCandidates, setAvailableCandidates] = useState<any[]>([]);
  const [selectedDepId, setSelectedDepId] = useState("");
  const [isAddingDep, setIsAddingDep] = useState(false);

  // Time Tracking State
  const [showLogTimeModal, setShowLogTimeModal] = useState(false);
  const [editingTimeLog, setEditingTimeLog] = useState<any>(null);
  const [showEstimateModal, setShowEstimateModal] = useState(false);
  const [timeSpentInput, setTimeSpentInput] = useState("");
  const [worklogDescription, setWorklogDescription] = useState("");
  const [workDateInput, setWorkDateInput] = useState(getTodayDate);
  const [editTimeSpentInput, setEditTimeSpentInput] = useState("");
  const [editWorklogDescription, setEditWorklogDescription] = useState("");
  const [editWorkDateInput, setEditWorkDateInput] = useState("");
  const [remainingOption, setRemainingOption] = useState<"auto" | "custom" | "leave">("auto");
  const [customRemainingInput, setCustomRemainingInput] = useState("");
  const [originalEstimateInput, setOriginalEstimateInput] = useState("");
  const [editRemainingInput, setEditRemainingInput] = useState("");

  // Validation Error States
  const [logWorkError, setLogWorkError] = useState("");
  const [customRemainingError, setCustomRemainingError] = useState("");
  const [originalEstimateError, setOriginalEstimateError] = useState("");
  const [remainingEstimateError, setRemainingEstimateError] = useState("");
  const [estimateModalError, setEstimateModalError] = useState("");
  const [editTimeLogError, setEditTimeLogError] = useState("");

  // Attachments State
  const [uploadingAttachment, setUploadingAttachment] = useState(false);
  const [attachmentError, setAttachmentError] = useState("");
  const [downloadingAttId, setDownloadingAttId] = useState<string | null>(null);
  const [previewAttachment, setPreviewAttachment] = useState<{ url: string; name: string; type: "pdf" | "docx" | "image"; text?: string } | null>(null);
  const [deletingAttId, setDeletingAttId] = useState<string | null>(null);
  const fileInputRef = useRef<HTMLInputElement>(null);

  // Time Tracking Audit History State
  const [timeLogAudits, setTimeLogAudits] = useState<any[]>([]);
  const [loadingAudits, setLoadingAudits] = useState(false);
  const [auditError, setAuditError] = useState("");
  const [showAuditHistory, setShowAuditHistory] = useState(false);

  const fetchTimeLogAudits = async (issueId: string) => {
    if (!issueId) return;
    try {
      setLoadingAudits(true);
      setAuditError("");
      const [timeLogRes, issueRes] = await Promise.all([
        axiosInstance.get(`/api/issues/${issueId}/timelogs/audit`),
        axiosInstance.get(`/api/issues/${issueId}/audit`),
      ]);
      // The time-log audit endpoint returns all audit records, including ISSUE_UPDATE.
      // The issue audit endpoint returns ISSUE_UPDATE records separately, so exclude
      // them from the first response before merging to avoid displaying duplicates.
      const timeLogOnly = (timeLogRes.data || []).filter(
        (audit: any) => (audit.action || "").toUpperCase() !== "ISSUE_UPDATE"
      );
      const combined = [...timeLogOnly, ...(issueRes.data || [])]
        .sort((a: any, b: any) =>
          new Date(b.timestamp || 0).getTime() - new Date(a.timestamp || 0).getTime()
        );
      setTimeLogAudits(combined);
    } catch (err: any) {
      console.error("Failed to load time log audit history", err);
      setAuditError(err.response?.data?.message || "Failed to load audit history.");
    } finally {
      setLoadingAudits(false);
    }
  };

  // Assignee & Project Team
  const [projectMembers, setProjectMembers] = useState<any[]>([]);
  const [isUpdatingAssignee, setIsUpdatingAssignee] = useState(false);
  const [availableSprints, setAvailableSprints] = useState<any[]>([]);
  const [issueProjectManagerId, setIssueProjectManagerId] = useState<string | null>(null);
  const [canManageWorkLogs, setCanManageWorkLogs] = useState(false);

  // Sharing & Feedback
  const [shareCopied, setShareCopied] = useState(false);
  const [successBanner, setSuccessBanner] = useState("");

  // Three-dot Menu & Title/Description Editing
  const [isMoreMenuOpen, setIsMoreMenuOpen] = useState(false);
  const moreMenuRef = useRef<HTMLDivElement>(null);

  // Drag state is scoped to the main issue dialog only.
  const [dialogOffset, setDialogOffset] = useState({ x: 0, y: 0 });
  const issueDialogContentRef = useRef<HTMLDivElement>(null);
  const dialogDragRef = useRef<{
    pointerId: number;
    startX: number;
    startY: number;
    startOffsetX: number;
    startOffsetY: number;
    width: number;
    height: number;
  } | null>(null);

  const [editTitle, setEditTitle] = useState("");
  const [editDescription, setEditDescription] = useState("");
  const [editDueDate, setEditDueDate] = useState("");

  // Delete Confirmation
  const [showDeleteConfirm, setShowDeleteConfirm] = useState(false);
  const [isDeleting, setIsDeleting] = useState(false);

  // Reset the dialog position whenever it closes or a different issue opens.
  useEffect(() => {
    setDialogOffset({ x: 0, y: 0 });
    dialogDragRef.current = null;
  }, [isOpen, issue?.id]);

  // Drag begins only from non-interactive parts of the issue header.
  const handleDialogPointerDown = (event: React.PointerEvent<HTMLDivElement>) => {
    if (event.button !== 0) return;

    const target = event.target as HTMLElement;
    if (
      target.closest(
        'button, a, input, textarea, select, option, [role="button"], [data-no-drag]'
      )
    ) {
      return;
    }

    const dialogElement = issueDialogContentRef.current;
    if (!dialogElement) return;

    const rect = dialogElement.getBoundingClientRect();
    dialogDragRef.current = {
      pointerId: event.pointerId,
      startX: event.clientX,
      startY: event.clientY,
      startOffsetX: dialogOffset.x,
      startOffsetY: dialogOffset.y,
      width: rect.width,
      height: rect.height,
    };

    event.preventDefault();
    event.currentTarget.setPointerCapture(event.pointerId);
  };

  const handleDialogPointerMove = (event: React.PointerEvent<HTMLDivElement>) => {
    const drag = dialogDragRef.current;
    if (!drag || drag.pointerId !== event.pointerId) return;

    const baseLeft = (window.innerWidth - drag.width) / 2;
    const baseTop = (window.innerHeight - drag.height) / 2;

    const desiredLeft =
      baseLeft + drag.startOffsetX + (event.clientX - drag.startX);
    const desiredTop =
      baseTop + drag.startOffsetY + (event.clientY - drag.startY);

    const minEdge = 12;
    const maxLeft = Math.max(minEdge, window.innerWidth - drag.width - minEdge);
    const maxTop = Math.max(minEdge, window.innerHeight - drag.height - minEdge);

    const clampedLeft = Math.min(maxLeft, Math.max(minEdge, desiredLeft));
    const clampedTop = Math.min(maxTop, Math.max(minEdge, desiredTop));

    setDialogOffset({
      x: clampedLeft - baseLeft,
      y: clampedTop - baseTop,
    });
  };

  const handleDialogPointerEnd = (event: React.PointerEvent<HTMLDivElement>) => {
    const drag = dialogDragRef.current;
    if (!drag || drag.pointerId !== event.pointerId) return;

    dialogDragRef.current = null;

    if (event.currentTarget.hasPointerCapture(event.pointerId)) {
      event.currentTarget.releasePointerCapture(event.pointerId);
    }
  };

  // Close More Menu on click outside
  useEffect(() => {
    const handleClickOutside = (event: MouseEvent) => {
      if (
        moreMenuRef.current &&
        !moreMenuRef.current.contains(event.target as Node)
      ) {
        setIsMoreMenuOpen(false);
      }
    };
    if (isMoreMenuOpen) {
      document.addEventListener("mousedown", handleClickOutside);
    }
    return () => {
      document.removeEventListener("mousedown", handleClickOutside);
    };
  }, [isMoreMenuOpen]);

  /* =====================
     Load initial issue & details
  ===================== */
  useEffect(() => {
    if (!isOpen || !issue?.id) {
      setLocalIssue(null);
      setActionError("");
      setSuccessBanner("");
      setIsEditingTitleAndDesc(false);
      return;
    }

    const loadIssueDetails = async () => {
      try {
        setLoading(true);
        setActionError("");
        setSuccessBanner("");

        // Fetch fresh issue data
        const res = await axiosInstance.get(`/api/issues/${issue.id}`);
        const freshIssue = res.data;
        setLocalIssue(freshIssue);
        setEditTitle(freshIssue.title || "");
        setEditDescription(freshIssue.description || "");
        setEditDueDate(freshIssue.dueDate || "");

        // Pre-fill estimate inputs
        setOriginalEstimateInput(
          freshIssue.originalEstimateMinutes ? formatMinutes(freshIssue.originalEstimateMinutes) : ""
        );
        setEditRemainingInput(
          freshIssue.remainingEstimateMinutes ? formatMinutes(freshIssue.remainingEstimateMinutes) : ""
        );

        // Fetch project team members (owner + members) for Assignee dropdown
        const currentProjId = freshIssue.projectId || selectedProject?.id;
        // Clear any previous issue's manager identity before loading this project.
        setIssueProjectManagerId(null);
        if (currentProjId) {
          try {
            const projRes = await axiosInstance.get(`/api/projects/${currentProjId}`);
            setIssueProjectManagerId(
              typeof projRes.data?.projectManagerId === "string"
                ? projRes.data.projectManagerId
                : null
            );
            const membersList: any[] = [];
            if (projRes.data?.owner) {
              membersList.push(projRes.data.owner);
            }
            if (Array.isArray(projRes.data?.members)) {
              for (const m of projRes.data.members) {
                if (!membersList.some((x) => x.id === m.id)) {
                  membersList.push(m);
                }
              }
            }
            setProjectMembers(membersList);
          } catch (pe) {
            console.error("Failed to load project members for assignee dropdown", pe);
          }
        }

        // Fetch subtasks if not a subtask itself
        if (freshIssue.type !== "SUBTASK") {
          try {
            const subRes = await axiosInstance.get(
              `/api/issues/${freshIssue.id}/subtasks`
            );
            setSubtasks(subRes.data || []);
          } catch (e) {
            console.error("Failed to load subtasks", e);
          }
        } else if (freshIssue.parentIssueId) {
          // If subtask, fetch parent details
          try {
            const parentRes = await axiosInstance.get(
              `/api/issues/${freshIssue.parentIssueId}`
            );
            setParentIssue(parentRes.data);
          } catch (e) {
            console.error("Failed to load parent issue", e);
          }
        }

        // Fetch dependencies and dependents
        try {
          const [depsRes, dependentsRes] = await Promise.all([
            axiosInstance.get(`/api/issues/${freshIssue.id}/dependencies`),
            axiosInstance.get(`/api/issues/${freshIssue.id}/dependents`),
          ]);
          setDependencies(depsRes.data || []);
          setDependents(dependentsRes.data || []);
        } catch (e) {
          console.error("Failed to load dependencies", e);
        }

        // Fetch project issues to allow linking new dependencies
        if (currentProjId) {
          try {
            const projIssuesRes = await axiosInstance.get(
              `/api/issues/project/${currentProjId}`
            );
            const candidates = (projIssuesRes.data || []).filter(
              (i: any) =>
                i.id !== freshIssue.id &&
                !freshIssue.dependencyIssueIds?.includes(i.id)
            );
            setAvailableCandidates(candidates);
          } catch (e) {
            console.error("Failed to load candidate issues", e);
          }
        }

        // Fetch audit history for time tracking
        fetchTimeLogAudits(freshIssue.id);
      } catch (err) {
        console.error("Failed to load issue", err);
      } finally {
        setLoading(false);
      }
    };

    loadIssueDetails();
  }, [isOpen, issue?.id, selectedProject?.id]);

  useEffect(() => {
    let cancelled = false;
    if (!isOpen || !localIssue?.id || !user?.id) {
      setCanManageWorkLogs(false);
      return;
    }

    setCanManageWorkLogs(false);
    axiosInstance
      .get(`/api/issues/${localIssue.id}/timelogs/permissions`)
      .then((res) => {
        if (!cancelled) setCanManageWorkLogs(res.data?.canManage === true);
      })
      .catch((err) => {
        console.error("Failed to load worklog permissions", err);
        if (!cancelled) setCanManageWorkLogs(false);
      });

    return () => {
      cancelled = true;
    };
  }, [isOpen, localIssue?.id, user?.id]);

  useEffect(() => {
    const projectId = localIssue?.projectId || selectedProject?.id;
    if (!isOpen || !projectId) {
      setAvailableSprints([]);
      return;
    }
    axiosInstance.get(`/api/sprints/project/${projectId}`)
      .then((res) => setAvailableSprints(res.data || []))
      .catch((err) => {
        console.error("Failed to load project sprints", err);
        setAvailableSprints([]);
      });
  }, [isOpen, localIssue?.projectId, selectedProject?.id]);

  /* =====================
     Fetch Assignee details
  ===================== */
  useEffect(() => {
    if (!localIssue?.assigneeId) {
      setAssignee(null);
      return;
    }

    const fetchAssignee = async () => {
      try {
        const res = await axiosInstance.get(
          `/api/users/${localIssue.assigneeId}`
        );
        setAssignee(res.data);
        if (res.data) {
          setProjectMembers((prev) => {
            if (prev.some((m) => m.id === res.data.id)) return prev;
            return [...prev, res.data];
          });
        }
      } catch (err) {
        console.error("Failed to load assignee", err);
      }
    };

    fetchAssignee();
  }, [localIssue?.assigneeId]);

  /* =====================
     Status Change Handler (Enforces Rules)
  ===================== */
  const handleStatusChange = async (newStatus: string) => {
    if (!localIssue || localIssue.status === newStatus) return;

    setActionError("");
    try {
      setLoading(true);
      const res = await axiosInstance.put(`/api/issues/${localIssue.id}`, {
        title: localIssue.title,
        description: localIssue.description,
        type: localIssue.type,
        priority: localIssue.priority,
        status: newStatus,
        projectId: localIssue.projectId,
        reporterId: localIssue.reporterId,
        assigneeId: localIssue.assigneeId,
        sprintId: localIssue.sprintId ?? null,
        order: localIssue.order ?? 0,
        comments: localIssue.comments ?? [],
        dueDate: localIssue.dueDate ?? null,
      });

      setLocalIssue(res.data);
      fetchTimeLogAudits(localIssue.id);
      onUpdate?.();
    } catch (err: any) {
      console.error("Failed to update status", err);
      const msg =
        err.response?.data?.message ||
        err.response?.data?.error ||
        "Status update failed. Verify all blocking dependencies or subtasks are resolved.";
      setActionError(msg);
    } finally {
      setLoading(false);
    }
  };

  const handleSprintChange = async (newSprintId: string) => {
    if (!localIssue || localIssue.type === "SUBTASK") return;
    setActionError("");
    try {
      setLoading(true);
      const res = await axiosInstance.put(`/api/issues/${localIssue.id}`, {
        ...localIssue,
        sprintId: newSprintId || null,
      });
      setLocalIssue(res.data);
      setSuccessBanner(newSprintId ? "Issue added to sprint successfully" : "Issue moved to backlog successfully");
      setTimeout(() => setSuccessBanner(""), 4000);
      fetchTimeLogAudits(localIssue.id);
      onUpdate?.();
    } catch (err: any) {
      setActionError(err.response?.data?.message || "Failed to update sprint.");
    } finally {
      setLoading(false);
    }
  };

  /* =====================
     Priority Change Handler
  ===================== */
  const handlePriorityChange = async (newPriority: string) => {
    if (!localIssue || localIssue.priority === newPriority) return;

    setActionError("");
    try {
      const res = await axiosInstance.put(`/api/issues/${localIssue.id}`, {
        ...localIssue,
        priority: newPriority,
      });
      setLocalIssue(res.data);
      fetchTimeLogAudits(localIssue.id);
      onUpdate?.();
    } catch (err: any) {
      setActionError(err.response?.data?.message || "Failed to update priority.");
    }
  };

  /* =====================
     Assignee Change Handler
  ===================== */
  const handleAssigneeChange = async (newAssigneeId: string) => {
    if (!localIssue) return;
    setIsUpdatingAssignee(true);
    setActionError("");
    try {
      const payload = {
        title: localIssue.title,
        description: localIssue.description,
        type: localIssue.type,
        priority: localIssue.priority,
        status: localIssue.status,
        projectId: localIssue.projectId,
        reporterId: localIssue.reporterId,
        assigneeId: newAssigneeId || "", // empty string unassigns in backend
        sprintId: localIssue.sprintId ?? null,
        order: localIssue.order ?? 0,
        comments: localIssue.comments ?? [],
        dueDate: localIssue.dueDate ?? null,
      };

      const res = await axiosInstance.put(
        `/api/issues/${localIssue.id}`,
        payload
      );
      setLocalIssue(res.data);

      if (!newAssigneeId) {
        setAssignee(null);
      } else {
        const found = projectMembers.find((m) => m.id === newAssigneeId);
        if (found) {
          setAssignee(found);
        } else {
          try {
            const uRes = await axiosInstance.get(`/api/users/${newAssigneeId}`);
            setAssignee(uRes.data);
          } catch (e) {
            // ignore
          }
        }
      }

      fetchTimeLogAudits(localIssue.id);
      setSuccessBanner(
        newAssigneeId
          ? "Assignee updated and real-time notification sent"
          : "Issue unassigned successfully"
      );
      setTimeout(() => setSuccessBanner(""), 4000);
      onUpdate?.();
    } catch (err: any) {
      console.error("Failed to update assignee", err);
      const msg =
        err.response?.data?.message ||
        err.response?.data?.error ||
        "Failed to update assignee.";
      setActionError(msg);
    } finally {
      setIsUpdatingAssignee(false);
    }
  };

  /* =====================
     Share Issue Handler
  ===================== */
  const handleShareIssue = async () => {
    if (!localIssue?.id) return;
    const shareUrl = `${window.location.origin}/?selectedIssue=${localIssue.id}`;
    try {
      if (typeof navigator !== "undefined" && navigator.clipboard && navigator.clipboard.writeText) {
        await navigator.clipboard.writeText(shareUrl);
      } else {
        const textArea = document.createElement("textarea");
        textArea.value = shareUrl;
        document.body.appendChild(textArea);
        textArea.select();
        document.execCommand("copy");
        document.body.removeChild(textArea);
      }
      setShareCopied(true);
      setSuccessBanner(`Shareable link copied to clipboard: ${shareUrl}`);
      setTimeout(() => setShareCopied(false), 2500);
      setTimeout(() => setSuccessBanner(""), 4500);
    } catch (err) {
      console.error("Failed to copy link", err);
      setActionError(`Could not copy link automatically. Link: ${shareUrl}`);
    }
  };

  /* =====================
    Title & Description Save Handler
  ===================== */
  const handleSaveTitleAndDesc = async () => {
    if (!localIssue || !editTitle.trim()) return;

    setActionError("");
    try {
      setIsSavingEdit(true);
      const res = await axiosInstance.put(`/api/issues/${localIssue.id}`, {
        title: editTitle.trim(),
        description: editDescription,
        dueDate: editDueDate || null,
        type: localIssue.type,
        priority: localIssue.priority,
        status: localIssue.status,
        projectId: localIssue.projectId,
        reporterId: localIssue.reporterId,
        assigneeId: localIssue.assigneeId,
        sprintId: localIssue.sprintId ?? null,
        order: localIssue.order ?? 0,
        comments: localIssue.comments ?? [],
      });

      setLocalIssue(res.data);
      fetchTimeLogAudits(localIssue.id);
      setIsEditingTitleAndDesc(false);
      setSuccessBanner("Issue details updated successfully");
      setTimeout(() => setSuccessBanner(""), 4000);
      onUpdate?.();
    } catch (err: any) {
      console.error("Failed to update issue details", err);
      setActionError(
        err.response?.data?.message || "Failed to update issue details."
      );
    } finally {
      setIsSavingEdit(false);
    }
  };

  /* =====================
     Delete Issue Handler
  ===================== */
  const handleDeleteIssue = async () => {
    if (!localIssue?.id) return;

    setActionError("");
    try {
      setIsDeleting(true);
      await axiosInstance.delete(`/api/issues/${localIssue.id}`);
      setShowDeleteConfirm(false);
      onClose();
      onUpdate?.();
    } catch (err: any) {
      console.error("Failed to delete issue", err);
      const msg =
        err.response?.data?.message ||
        err.response?.data?.error ||
        "Failed to delete issue. Ensure subtasks are deleted or reassigned first.";
      setShowDeleteConfirm(false);
      setActionError(msg);
    } finally {
      setIsDeleting(false);
    }
  };

  /* =====================
     Subtasks Handlers
  ===================== */
  const handleCreateSubtask = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!newSubtaskTitle.trim() || !localIssue || !user) return;

    setActionError("");
    try {
      setLoading(true);
      const res = await axiosInstance.post(
        `/api/issues/${localIssue.id}/subtasks`,
        {
          title: newSubtaskTitle.trim(),
          projectId: localIssue.projectId,
          reporterId: user.id,
          priority: "MEDIUM",
          status: "TODO",
        }
      );

      setSubtasks((prev) => [...prev, res.data]);
      setNewSubtaskTitle("");
      setIsAddingSubtask(false);
      onUpdate?.();
    } catch (err: any) {
      setActionError(
        err.response?.data?.message || "Failed to create subtask."
      );
    } finally {
      setLoading(false);
    }
  };

  const handleToggleSubtaskStatus = async (subtask: any) => {
    const nextStatus = subtask.status === "DONE" ? "TODO" : "DONE";
    setActionError("");

    try {
      const res = await axiosInstance.put(`/api/issues/${subtask.id}`, {
        ...subtask,
        status: nextStatus,
      });

      setSubtasks((prev) =>
        prev.map((s) => (s.id === subtask.id ? res.data : s))
      );
      onUpdate?.();
    } catch (err: any) {
      setActionError(
        err.response?.data?.message || "Failed to toggle subtask status."
      );
    }
  };

  const handleDeleteSubtask = async (subtaskId: string) => {
    if (!confirm("Are you sure you want to delete this subtask?")) return;

    setActionError("");
    try {
      await axiosInstance.delete(`/api/issues/${subtaskId}`);
      setSubtasks((prev) => prev.filter((s) => s.id !== subtaskId));
      onUpdate?.();
    } catch (err: any) {
      setActionError(
        err.response?.data?.message || "Failed to delete subtask."
      );
    }
  };

  /* =====================
     Dependencies Handlers
  ===================== */
  const handleAddDependency = async () => {
    if (!selectedDepId || !localIssue) return;

    setActionError("");
    try {
      setLoading(true);
      const currentDepIds = dependencies.map((d) => d.id);
      const updatedDepIds = Array.from(new Set([...currentDepIds, selectedDepId]));

      await axiosInstance.put(
        `/api/issues/${localIssue.id}/dependencies`,
        updatedDepIds
      );

      // Refresh dependencies
      const depsRes = await axiosInstance.get(
        `/api/issues/${localIssue.id}/dependencies`
      );
      setDependencies(depsRes.data || []);
      fetchTimeLogAudits(localIssue.id);

      // Update candidates
      setAvailableCandidates((prev) =>
        prev.filter((c) => c.id !== selectedDepId)
      );

      setSelectedDepId("");
      setIsAddingDep(false);
      onUpdate?.();
    } catch (err: any) {
      console.error("Failed to add dependency", err);
      setActionError(
        err.response?.data?.message ||
          "Failed to link dependency. Circular dependency or invalid task."
      );
    } finally {
      setLoading(false);
    }
  };

  const handleRemoveDependency = async (depId: string) => {
    if (!localIssue) return;

    setActionError("");
    try {
      setLoading(true);
      const updatedDepIds = dependencies
        .map((d) => d.id)
        .filter((id) => id !== depId);

      await axiosInstance.put(
        `/api/issues/${localIssue.id}/dependencies`,
        updatedDepIds
      );

      // Refresh dependencies
      const depsRes = await axiosInstance.get(
        `/api/issues/${localIssue.id}/dependencies`
      );
      setDependencies(depsRes.data || []);
      fetchTimeLogAudits(localIssue.id);
      onUpdate?.();
    } catch (err: any) {
      setActionError(
        err.response?.data?.message || "Failed to remove dependency."
      );
    } finally {
      setLoading(false);
    }
  };

  /* =====================
     Time Tracking Handlers
  ===================== */
  const openLogTimeModal = () => {
    setLogWorkError("");
    setCustomRemainingError("");
    setTimeSpentInput("");
    setWorklogDescription("");
    setWorkDateInput(getTodayDate());
    setRemainingOption("auto");
    setCustomRemainingInput("");
    setShowLogTimeModal(true);
  };

  const openEstimateModal = () => {
    setOriginalEstimateError("");
    setRemainingEstimateError("");
    setEstimateModalError("");
    setOriginalEstimateInput(
      localIssue?.originalEstimateMinutes
        ? formatMinutes(localIssue.originalEstimateMinutes)
        : ""
    );
    setEditRemainingInput(
      localIssue?.remainingEstimateMinutes
        ? formatMinutes(localIssue.remainingEstimateMinutes)
        : ""
    );
    setShowEstimateModal(true);
  };

  const handleLogWork = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!localIssue || !user) return;

    const timeSpentCheck = validateTimeInput(timeSpentInput, {
      fieldName: "Time spent",
      allowZero: false,
      required: true,
    });

    if (!timeSpentCheck.isValid) {
      setLogWorkError(timeSpentCheck.errorMessage || "Please enter a valid time spent (e.g. 2h, 30m, 1h 30m).");
      return;
    }

    let remainingMinutes: number | null = null;
    if (remainingOption === "custom") {
      const customCheck = validateTimeInput(customRemainingInput, {
        fieldName: "Remaining estimate",
        allowZero: true,
        required: true,
      });
      if (!customCheck.isValid) {
        setCustomRemainingError(customCheck.errorMessage || "Please enter a valid remaining estimate.");
        return;
      }
      remainingMinutes = customCheck.minutes;
    } else if (remainingOption === "leave") {
      remainingMinutes = localIssue.remainingEstimateMinutes ?? 0;
    }

    setLogWorkError("");
    setCustomRemainingError("");
    setActionError("");

    try {
      setLoading(true);
      const res = await axiosInstance.post(
        `/api/issues/${localIssue.id}/timelogs`,
        {
          userId: user.id,
          userName: user.name || user.email,
          timeSpentMinutes: timeSpentCheck.minutes,
          description: worklogDescription.trim() || "Worked on issue",
          workDate: workDateInput,
          remainingEstimateMode: remainingOption === "auto"
            ? "AUTO"
            : remainingOption === "leave"
              ? "LEAVE"
              : "CUSTOM",
          remainingEstimateMinutes: remainingMinutes,
        }
      );

      setLocalIssue(res.data);
      setShowLogTimeModal(false);
      setTimeSpentInput("");
      setWorklogDescription("");
      setWorkDateInput(getTodayDate());
      setCustomRemainingInput("");
      setSuccessBanner("Work logged successfully");
      setTimeout(() => setSuccessBanner(""), 4000);
      onUpdate?.();
      fetchTimeLogAudits(localIssue.id);
    } catch (err: any) {
      const msg = err.response?.data?.message || err.response?.data?.error || "Failed to log time.";
      setLogWorkError(msg);
    } finally {
      setLoading(false);
    }
  };

  const openEditTimeLog = (log: any) => {
    setEditingTimeLog(log);
    setEditTimeSpentInput(formatMinutes(log.timeSpentMinutes));
    setEditWorklogDescription(log.description || "");
    setEditWorkDateInput(log.workDate || getTodayDate());
    setEditTimeLogError("");
  };

  const handleUpdateTimeLog = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!localIssue || !editingTimeLog) return;

    const timeSpentCheck = validateTimeInput(editTimeSpentInput, {
      fieldName: "Time spent",
      allowZero: false,
      required: true,
    });

    if (!timeSpentCheck.isValid) {
      setEditTimeLogError(timeSpentCheck.errorMessage || "Please enter a valid time spent (e.g. 2h, 30m, 1h 30m).");
      return;
    }

    setEditTimeLogError("");
    setActionError("");

    try {
      setLoading(true);
      const res = await axiosInstance.put(
        `/api/issues/${localIssue.id}/timelogs/${editingTimeLog.id}`,
        {
          timeSpentMinutes: timeSpentCheck.minutes,
          description: editWorklogDescription.trim() || "Worked on issue",
          workDate: editWorkDateInput,
        }
      );
      setLocalIssue(res.data);
      setEditingTimeLog(null);
      setSuccessBanner("Work log updated successfully");
      setTimeout(() => setSuccessBanner(""), 4000);
      onUpdate?.();
      fetchTimeLogAudits(localIssue.id);
    } catch (err: any) {
      const msg = err.response?.data?.message || err.response?.data?.error || "Failed to update work log.";
      setEditTimeLogError(msg);
    } finally {
      setLoading(false);
    }
  };

  const handleDeleteTimeLog = async (logId: string) => {
    if (!confirm("Are you sure you want to delete this worklog?")) return;

    setActionError("");
    try {
      setLoading(true);
      const res = await axiosInstance.delete(
        `/api/issues/${localIssue.id}/timelogs/${logId}`
      );
      setLocalIssue(res.data);
      setSuccessBanner("Work log deleted successfully");
      setTimeout(() => setSuccessBanner(""), 4000);
      onUpdate?.();
      fetchTimeLogAudits(localIssue.id);
    } catch (err: any) {
      setActionError(
        err.response?.data?.message || "Failed to delete worklog."
      );
    } finally {
      setLoading(false);
    }
  };

  const handleSaveEstimate = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!localIssue) return;

    let hasError = false;
    let originalMinutes: number | null = null;
    let remainingMinutes: number | null = null;

    if (originalEstimateInput.trim()) {
      const origCheck = validateTimeInput(originalEstimateInput, {
        fieldName: "Original estimate",
        allowZero: true,
        required: false,
      });
      if (!origCheck.isValid) {
        setOriginalEstimateError(origCheck.errorMessage || "Original estimate cannot be negative.");
        hasError = true;
      } else {
        originalMinutes = origCheck.minutes;
        setOriginalEstimateError("");
      }
    } else {
      setOriginalEstimateError("");
    }

    if (editRemainingInput.trim()) {
      const remCheck = validateTimeInput(editRemainingInput, {
        fieldName: "Remaining estimate",
        allowZero: true,
        required: false,
      });
      if (!remCheck.isValid) {
        setRemainingEstimateError(remCheck.errorMessage || "Remaining estimate cannot be negative.");
        hasError = true;
      } else {
        remainingMinutes = remCheck.minutes;
        setRemainingEstimateError("");
      }
    } else {
      setRemainingEstimateError("");
    }

    if (hasError) {
      return;
    }

    setOriginalEstimateError("");
    setRemainingEstimateError("");
    setEstimateModalError("");
    setActionError("");

    try {
      setLoading(true);
      const res = await axiosInstance.put(
        `/api/issues/${localIssue.id}/estimate`,
        {
          originalEstimateMinutes: originalMinutes,
          remainingEstimateMinutes: remainingMinutes,
        }
      );

      setLocalIssue(res.data);
      fetchTimeLogAudits(localIssue.id);
      setShowEstimateModal(false);
      setSuccessBanner("Estimate updated successfully");
      setTimeout(() => setSuccessBanner(""), 4000);
      onUpdate?.();
    } catch (err: any) {
      const msg = err.response?.data?.message || err.response?.data?.error || "Failed to update estimate.";
      setEstimateModalError(msg);
    } finally {
      setLoading(false);
    }
  };

  /* =====================
     Attachments Handlers
  ===================== */
  const handleFileUpload = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file || !localIssue) return;

    e.target.value = "";

    if (file.size > 10 * 1024 * 1024) {
      setAttachmentError("File size exceeds maximum allowed limit of 10 MB.");
      return;
    }

    const ext = file.name.slice(file.name.lastIndexOf(".")).toLowerCase();
    const allowed = [".pdf", ".png", ".jpg", ".jpeg", ".docx"];
    if (!allowed.includes(ext)) {
      setAttachmentError("Unsupported file type. Please upload PDF, PNG, JPG, or DOCX.");
      return;
    }

    try {
      setUploadingAttachment(true);
      setAttachmentError("");
      const formData = new FormData();
      formData.append("file", file);

      const res = await axiosInstance.post(
        `/api/issues/${localIssue.id}/attachments`,
        formData,
        {
          headers: {
            "Content-Type": "multipart/form-data",
          },
        }
      );

      setLocalIssue(res.data);
      setSuccessBanner("Attachment uploaded successfully");
      setTimeout(() => setSuccessBanner(""), 4000);
      onUpdate?.();
    } catch (err: any) {
      console.error("Failed to upload attachment", err);
      setAttachmentError(
        err.response?.data?.message || err.response?.data?.error || "Failed to upload attachment."
      );
    } finally {
      setUploadingAttachment(false);
    }
  };

  const handlePreviewAttachment = async (att: any) => {
    if (!localIssue || !att?.id) return;
    try {
      setDownloadingAttId(att.id);
      setAttachmentError("");
      const res = await axiosInstance.get(
        `/api/issues/${localIssue.id}/attachments/${att.id}/download`,
        { responseType: "blob" }
      );
      const fileName = att.originalFilename || "Attachment preview";
      const lowerFileName = fileName.toLowerCase();
      const fileType = (att.fileType || "").toLowerCase();
      const isDocx = lowerFileName.endsWith(".docx");
      const isImage = fileType.startsWith("image/") || /\.(png|jpe?g)$/i.test(lowerFileName);

      if (isDocx) {
        const browserWindow = window as any;
        if (!browserWindow.mammoth) {
          await new Promise<void>((resolve, reject) => {
            const existingScript = document.querySelector<HTMLScriptElement>(
              'script[data-mammoth-preview="true"]'
            );
            if (existingScript) {
              existingScript.addEventListener("load", () => resolve(), { once: true });
              existingScript.addEventListener("error", () => reject(new Error("Could not load DOCX preview library.")), { once: true });
              return;
            }
            const script = document.createElement("script");
            script.src = "https://unpkg.com/mammoth@1.9.0/mammoth.browser.min.js";
            script.async = true;
            script.dataset.mammothPreview = "true";
            script.onload = () => resolve();
            script.onerror = () => reject(new Error("Could not load DOCX preview library."));
            document.head.appendChild(script);
          });
        }

        const result = await browserWindow.mammoth.extractRawText({
          arrayBuffer: await res.data.arrayBuffer(),
        });
        setPreviewAttachment({ url: "", name: fileName, type: "docx", text: result.value || "This document contains no readable text." });
      } else if (isImage) {
        const imageMimeType = fileType.startsWith("image/")
          ? fileType
          : lowerFileName.endsWith(".png")
            ? "image/png"
            : "image/jpeg";
        const blob = new Blob([res.data], { type: imageMimeType });
        const url = window.URL.createObjectURL(blob);
        setPreviewAttachment({ url, name: fileName, type: "image" });
      } else {
        const blob = new Blob([res.data], { type: "application/pdf" });
        const url = window.URL.createObjectURL(blob);
        setPreviewAttachment({ url, name: fileName, type: "pdf" });
      }
    } catch (err: any) {
      console.error("Failed to preview attachment", err);
      setAttachmentError(err.response?.data?.message || err.message || "Failed to preview attachment.");
    } finally {
      setDownloadingAttId(null);
    }
  };

  const handleCloseAttachmentPreview = () => {
    if (previewAttachment?.url) window.URL.revokeObjectURL(previewAttachment.url);
    setPreviewAttachment(null);
  };

  const handleDownloadAttachment = async (att: any) => {
    if (!localIssue || !att?.id) return;
    try {
      setDownloadingAttId(att.id);
      setAttachmentError("");
      const res = await axiosInstance.get(
        `/api/issues/${localIssue.id}/attachments/${att.id}/download`,
        { responseType: "blob" }
      );

      const blob = new Blob([res.data], {
        type: att.fileType || res.headers["content-type"] || "application/octet-stream",
      });
      const downloadUrl = window.URL.createObjectURL(blob);
      const link = document.createElement("a");
      link.href = downloadUrl;
      link.download = att.originalFilename || "attachment";
      document.body.appendChild(link);
      link.click();
      document.body.removeChild(link);
      window.URL.revokeObjectURL(downloadUrl);
    } catch (err: any) {
      console.error("Failed to download attachment", err);
      setAttachmentError(
        err.response?.data?.message || "Failed to download attachment."
      );
    } finally {
      setDownloadingAttId(null);
    }
  };

  const handleDeleteAttachment = async (attId: string) => {
    if (!localIssue || !confirm("Are you sure you want to delete this attachment?")) return;
    try {
      setDeletingAttId(attId);
      setAttachmentError("");
      const res = await axiosInstance.delete(
        `/api/issues/${localIssue.id}/attachments/${attId}`
      );
      setLocalIssue(res.data);
      setSuccessBanner("Attachment deleted successfully");
      setTimeout(() => setSuccessBanner(""), 4000);
      onUpdate?.();
    } catch (err: any) {
      console.error("Failed to delete attachment", err);
      setAttachmentError(
        err.response?.data?.message || "Failed to delete attachment."
      );
    } finally {
      setDeletingAttId(null);
    }
  };

  const canManageAttachment = (att: any) => {
    if (!user) return false;
    const isProjectManager =
      !!selectedProject?.ownerId &&
      (selectedProject.ownerId === user.id ||
        (user.email && selectedProject.ownerId.toLowerCase() === user.email.toLowerCase()));
    const isAdmin = user.role?.toUpperCase() === "ADMIN";
    const isProjectMember = !!selectedProject?.memberIds?.some((memberId) => typeof memberId === "string" && (memberId.toLowerCase() === user.id.toLowerCase() || (!!user.email && memberId.toLowerCase() === user.email.toLowerCase())));
    if (isProjectManager || (isAdmin && (!selectedProject || isProjectMember))) return true;

    const isAssignee =
      !!localIssue?.assigneeId &&
      (localIssue.assigneeId === user.id ||
        (user.email && localIssue.assigneeId.toLowerCase() === user.email.toLowerCase()));
    if (isAssignee) return true;

    return (
      att?.uploaderId === user.id ||
      (user.email && att?.uploaderId?.toLowerCase() === user.email.toLowerCase())
    );
  };

  /* =====================
     Comments
  ===================== */
  const saveComment = async () => {
    if (!commentText.trim() || !user || !localIssue) return;

    try {
      setLoading(true);
      const updatedComments = [
        ...(localIssue.comments || []),
        `${user.name}: ${commentText.trim()}`,
      ];

      const res = await axiosInstance.put(`/api/issues/${localIssue.id}`, {
        ...localIssue,
        comments: updatedComments,
      });

      setLocalIssue(res.data);
      setCommentText("");
      onUpdate?.();
    } catch (err: any) {
      setActionError(err.response?.data?.message || "Failed to save comment.");
    } finally {
      setLoading(false);
    }
  };

  // Helper calculation for time tracking progress
  const timeSpent = localIssue?.timeSpentMinutes || 0;
  const remaining = localIssue?.remainingEstimateMinutes || 0;
  const original = localIssue?.originalEstimateMinutes || 0;
  const totalTracked = Math.max(timeSpent + remaining, original);
  const spentPercent = totalTracked > 0 ? Math.min(100, Math.round((timeSpent / totalTracked) * 100)) : 0;
  const canManageWorkLog = (_log: any) => canManageWorkLogs;

  // Helper check: Is this task blocked by an incomplete dependency?
  const hasIncompleteDependencies = dependencies.some(
    (dep) => dep.status !== "DONE"
  );
  const completedSubtasksCount = subtasks.filter(
    (s) => s.status === "DONE"
  ).length;

  return (
    <Dialog open={isOpen} onOpenChange={onClose}>
    <DialogContent
      ref={issueDialogContentRef}
      showCloseButton={false}
      style={{
        left: `calc(50% + ${dialogOffset.x}px)`,
        top: `calc(50% + ${dialogOffset.y}px)`,
        resize: "both",
        width: "900px",
        height: "80vh",
        minWidth: "350px",
        minHeight: "300px",
        maxWidth: "90vw",
        maxHeight: "90vh",
        overflow: "auto",
      }}
      className="p-0 gap-0 border-none shadow-2xl"
    >
        <DialogHeader
          onPointerDown={handleDialogPointerDown}
          onPointerMove={handleDialogPointerMove}
          onPointerUp={handleDialogPointerEnd}
          onPointerCancel={handleDialogPointerEnd}
          onLostPointerCapture={handleDialogPointerEnd}
          className="p-4 border-b bg-[#FAFBFC] flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between cursor-grab active:cursor-grabbing select-none touch-none"
        >
          <DialogTitle className="flex min-w-0 items-center gap-2 text-sm text-[#5E6C84] font-normal">
            <span className="font-bold text-[#172B4D] shrink-0">
              {localIssue?.key || "ISSUE"}
            </span>
            <span>•</span>
            <span className="font-medium truncate max-w-[260px] sm:max-w-[360px]">
              {localIssue?.title ?? "Loading..."}
            </span>
          </DialogTitle>

          <DialogDescription className="sr-only">
            Details, subtasks, dependencies, and time tracking for {localIssue?.key || "issue"}
          </DialogDescription>

          <div className="flex w-full flex-wrap items-center justify-end gap-2 shrink-0 sm:w-auto">
            {/* Edit Issue Button */}
            <Button
              variant="outline"
              size="sm"
              onClick={() => {
                setIsMoreMenuOpen(false);
                setIsEditingTitleAndDesc(true);
                setEditTitle(localIssue?.title || "");
                setEditDescription(localIssue?.description || "");
                setEditDueDate(localIssue?.dueDate || "");
              }}
              className="h-9 px-3 text-sm font-semibold border-blue-600 text-blue-700 hover:bg-blue-50 flex items-center gap-2"
            >
              <Pencil className="h-4 w-4" />
              Edit Issue
            </Button>

            {/* Share Button */}
            <Button
              variant="outline"
              size="sm"
              onClick={handleShareIssue}
              className="h-9 px-2.5 text-xs text-[#42526E] border-[#DFE1E6] hover:bg-gray-100 flex items-center gap-1.5"
              title="Share issue link"
            >
              {shareCopied ? (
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

            {/* More Options: Copy Link and Delete */}
            <div className="relative" ref={moreMenuRef}>
              <Button
                variant="outline"
                size="icon"
                onClick={() => setIsMoreMenuOpen((prev) => !prev)}
                className="h-9 w-9 text-[#42526E] border-[#DFE1E6] hover:bg-gray-100"
                title="More options"
              >
                <MoreHorizontal className="h-4 w-4" />
              </Button>

              {isMoreMenuOpen && (
                <div className="absolute right-0 left-auto mt-1 w-48 max-w-[calc(100vw-2rem)] rounded-md bg-white py-1 shadow-lg ring-1 ring-black ring-opacity-5 z-[100] border border-[#DFE1E6]">
                  <button
                    onClick={() => {
                      setIsMoreMenuOpen(false);
                      handleShareIssue();
                    }}
                    className="flex w-full items-center px-4 py-2 text-xs text-[#172B4D] hover:bg-gray-100"
                  >
                    <Copy className="mr-2 h-3.5 w-3.5 text-[#5E6C84]" />
                    <span>Copy Issue Link</span>
                  </button>
                  <div className="my-1 border-t border-[#DFE1E6]" />
                  <button
                    onClick={() => {
                      setIsMoreMenuOpen(false);
                      setShowDeleteConfirm(true);
                    }}
                    className="flex w-full items-center px-4 py-2 text-xs text-red-600 hover:bg-red-50"
                  >
                    <Trash2 className="mr-2 h-3.5 w-3.5 text-red-600" />
                    <span>Delete Issue</span>
                  </button>
                </div>
              )}
            </div>

            {/* Red Close Button */}
            <Button
              variant="outline"
              size="sm"
              onClick={onClose}
              className="h-9 px-3 border-red-600 bg-red-600 text-white hover:bg-red-700 hover:text-white flex items-center gap-1.5"
            >
              <X className="h-4 w-4" />
              Close
            </Button>
          </div>
        </DialogHeader>

        {/* Success Banner */}
        {successBanner && (
          <div className="m-4 mb-0 flex items-center justify-between rounded-md bg-green-50 border border-green-200 p-3 text-sm text-green-800">
            <div className="flex items-center gap-2">
              <CheckCircle2 className="h-4 w-4 shrink-0 text-green-600" />
              <span>{successBanner}</span>
            </div>
            <button
              onClick={() => setSuccessBanner("")}
              className="text-green-600 hover:text-green-800"
            >
              <X className="h-4 w-4" />
            </button>
          </div>
        )}

        {/* Action Error Banner */}
        {actionError && (
          <div className="m-4 flex items-center justify-between rounded-md bg-red-50 border border-red-200 p-3 text-sm text-red-700">
            <div className="flex items-center gap-2">
              <AlertCircle className="h-4 w-4 shrink-0 text-red-600" />
              <span>{actionError}</span>
            </div>
            <button
              onClick={() => setActionError("")}
              className="text-red-500 hover:text-red-700"
            >
              <X className="h-4 w-4" />
            </button>
          </div>
        )}

        {/* Blocked Warning Banner */}
        {hasIncompleteDependencies && localIssue?.status !== "DONE" && (
          <div className="mx-4 mt-2 mb-0 flex items-center gap-2 rounded-md bg-amber-50 border border-amber-200 p-3 text-xs text-amber-800">
            <AlertTriangle className="h-4 w-4 shrink-0 text-amber-600" />
            <div>
              <span className="font-bold">This task is blocked.</span> It has
              unresolved dependencies and cannot be started until they are marked
              Done.
            </div>
          </div>
        )}

        {!localIssue || loading ? (
          <div className="flex h-64 items-center justify-center text-sm text-[#6B778C]">
            Loading issue details...
          </div>
        ) : (
          <div className="flex flex-col md:flex-row">
            {/* Main Column */}
            <div className="flex-1 p-6 space-y-6">
              {/* Parent Task Badge (if this is a subtask) */}
              {localIssue.type === "SUBTASK" && parentIssue && (
                <div className="flex items-center gap-2 rounded bg-teal-50 border border-teal-200 p-2 text-xs text-teal-900">
                  <span className="font-bold">Subtask of:</span>
                  <span className="font-semibold">{parentIssue.key}</span>
                  <span className="truncate">{parentIssue.title}</span>
                  <Badge variant="outline" className="ml-auto text-[10px]">
                    {parentIssue.status}
                  </Badge>
                </div>
              )}

              {/* Title & Description */}
              {isEditingTitleAndDesc ? (
                <div className="space-y-4 rounded-lg border border-[#0052CC] bg-[#FAFBFC] p-4">
                  <div>
                    <label className="text-xs font-bold uppercase text-[#5E6C84] mb-1 block">
                      Title
                    </label>
                    <Input
                      value={editTitle}
                      onChange={(e) => setEditTitle(e.target.value)}
                      placeholder="Issue title"
                      className="text-base font-semibold border-[#DFE1E6] bg-white focus-visible:ring-[#0052CC]"
                      autoFocus
                    />
                  </div>
                  <div>
                    <label className="text-xs font-bold uppercase text-[#5E6C84] mb-1 block">
                      Description
                    </label>
                    <Textarea
                      value={editDescription}
                      onChange={(e) => setEditDescription(e.target.value)}
                      placeholder="Add a more detailed description..."
                      rows={4}
                      className="text-sm border-[#DFE1E6] bg-white focus-visible:ring-[#0052CC]"
                    />
                  </div>

                  <div>
                    <label className="text-xs font-bold uppercase text-[#5E6C84] mb-1 block">
                      Due Date
                    </label>
                    <Input
                      type="date"
                      value={editDueDate}
                      onChange={(e) => setEditDueDate(e.target.value)}
                      className="h-9 border-[#DFE1E6] bg-white focus-visible:ring-[#0052CC]"
                    />
                    <p className="text-xs text-[#5E6C84] mt-1">
                      Leave empty to remove the due date.
                    </p>
                  </div>

                  <div className="flex items-center gap-2">
                    <Button
                      size="sm"
                      onClick={handleSaveTitleAndDesc}
                      disabled={isSavingEdit || !editTitle.trim()}
                      className="bg-[#0052CC] hover:bg-[#0747A6] text-white"
                    >
                      {isSavingEdit ? "Saving..." : "Save Changes"}
                    </Button>
                    <Button
                      size="sm"
                      variant="outline"
                      onClick={() => {
                        setIsEditingTitleAndDesc(false);
                        setEditTitle(localIssue.title || "");
                        setEditDescription(localIssue.description || "");
                        setEditDueDate(localIssue.dueDate || "");
                      }}
                      disabled={isSavingEdit}
                    >
                      Cancel
                    </Button>
                  </div>
                </div>
              ) : (
                <div>
                  <div className="group flex items-start justify-between">
                    <h2 className="text-2xl font-bold text-[#172B4D] mb-3">
                      {localIssue.title}
                    </h2>
                    <Button
                      variant="ghost"
                      size="icon"
                      className="opacity-0 group-hover:opacity-100 transition-opacity h-8 w-8 text-[#5E6C84] hover:text-[#0052CC]"
                      onClick={() => {
                        setIsEditingTitleAndDesc(true);
                        setEditTitle(localIssue.title || "");
                        setEditDescription(localIssue.description || "");
                      }}
                      title="Edit title & description"
                    >
                      <Pencil className="h-4 w-4" />
                    </Button>
                  </div>
                  <h3 className="text-xs font-bold uppercase text-[#5E6C84] mb-1">
                    Description
                  </h3>
                  <div
                    onClick={() => {
                      setIsEditingTitleAndDesc(true);
                      setEditTitle(localIssue.title || "");
                      setEditDescription(localIssue.description || "");
                    }}
                    className="text-sm text-[#42526E] whitespace-pre-wrap rounded-md bg-[#F4F5F7] p-3 border border-[#DFE1E6] cursor-pointer hover:border-[#0052CC] transition-colors"
                    title="Click to edit description"
                  >
                    {localIssue.description || "No description provided. Click to add one."}
                  </div>
                </div>
              )}

              {/* =========================================================
                  SUBTASKS PANEL (Only for non-subtask issues)
                 ========================================================= */}
              {localIssue.type !== "SUBTASK" && (
                <div className="rounded-lg border border-[#DFE1E6] bg-white p-4 space-y-3">
                  <div className="flex items-center justify-between">
                    <div className="flex items-center gap-2">
                      <GitBranch className="h-4 w-4 text-[#0052CC]" />
                      <h3 className="text-sm font-bold text-[#172B4D]">
                        Subtasks
                      </h3>
                      <Badge variant="outline" className="text-xs">
                        {completedSubtasksCount} of {subtasks.length} done
                      </Badge>
                    </div>

                    {!isAddingSubtask && (
                      <Button
                        size="sm"
                        variant="ghost"
                        className="text-[#0052CC] hover:bg-[#DEEBFF] text-xs h-8"
                        onClick={() => setIsAddingSubtask(true)}
                      >
                        <Plus className="h-3.5 w-3.5 mr-1" />
                        Create subtask
                      </Button>
                    )}
                  </div>

                  {/* Progress bar */}
                  {subtasks.length > 0 && (
                    <div className="w-full bg-gray-200 h-1.5 rounded-full overflow-hidden">
                      <div
                        className="bg-green-600 h-1.5 transition-all duration-300"
                        style={{
                          width: `${
                            (completedSubtasksCount / subtasks.length) * 100
                          }%`,
                        }}
                      />
                    </div>
                  )}

                  {/* Subtasks List */}
                  <div className="space-y-1.5">
                    {subtasks.map((st) => {
                      const isDone = st.status === "DONE";
                      return (
                        <div
                          key={st.id}
                          className="flex items-center justify-between rounded border border-[#DFE1E6] p-2 hover:bg-[#F4F5F7] text-sm group"
                        >
                          <div className="flex items-center gap-2 min-w-0">
                            <input
                              type="checkbox"
                              checked={isDone}
                              onChange={() => handleToggleSubtaskStatus(st)}
                              className="h-4 w-4 rounded border-gray-300 text-[#0052CC] focus:ring-[#0052CC] cursor-pointer"
                            />
                            <span
                              className={`truncate ${
                                isDone
                                  ? "line-through text-gray-400"
                                  : "text-[#172B4D]"
                              }`}
                            >
                              {st.title}
                            </span>
                          </div>

                          <div className="flex items-center gap-2 shrink-0">
                            <Badge
                              className={`text-[10px] ${
                                isDone
                                  ? "bg-green-100 text-green-800"
                                  : "bg-blue-100 text-blue-800"
                              }`}
                            >
                              {st.status}
                            </Badge>
                            <Button
                              variant="ghost"
                              size="icon"
                              className="h-6 w-6 text-gray-400 hover:text-red-600 opacity-0 group-hover:opacity-100 transition-opacity"
                              onClick={() => handleDeleteSubtask(st.id)}
                            >
                              <Trash2 className="h-3.5 w-3.5" />
                            </Button>
                          </div>
                        </div>
                      );
                    })}

                    {subtasks.length === 0 && !isAddingSubtask && (
                      <p className="text-xs text-gray-500 italic py-1">
                        No subtasks created yet. Break this task into smaller steps.
                      </p>
                    )}
                  </div>

                  {/* Add Subtask Form */}
                  {isAddingSubtask && (
                    <form
                      onSubmit={handleCreateSubtask}
                      className="flex gap-2 pt-1"
                    >
                      <Input
                        autoFocus
                        placeholder="What needs to be done?"
                        value={newSubtaskTitle}
                        onChange={(e) => setNewSubtaskTitle(e.target.value)}
                        className="h-8 text-xs border-[#DFE1E6] focus-visible:ring-[#0052CC]"
                      />
                      <Button
                        type="submit"
                        size="sm"
                        className="h-8 bg-[#0052CC] text-white hover:bg-[#0747A6] text-xs shrink-0"
                        disabled={!newSubtaskTitle.trim() || loading}
                      >
                        Add
                      </Button>
                      <Button
                        type="button"
                        variant="ghost"
                        size="sm"
                        className="h-8 text-xs"
                        onClick={() => {
                          setIsAddingSubtask(false);
                          setNewSubtaskTitle("");
                        }}
                      >
                        Cancel
                      </Button>
                    </form>
                  )}
                </div>
              )}

              {/* =========================================================
                  DEPENDENCIES PANEL (Blocked By & Blocks)
                 ========================================================= */}
              <div className="rounded-lg border border-[#DFE1E6] bg-white p-4 space-y-4">
                <div className="flex items-center justify-between border-b pb-2">
                  <div className="flex items-center gap-2">
                    <Link2 className="h-4 w-4 text-[#0052CC]" />
                    <h3 className="text-sm font-bold text-[#172B4D]">
                      Issue Dependencies
                    </h3>
                  </div>

                  {!isAddingDep && (
                    <Button
                      size="sm"
                      variant="ghost"
                      className="text-[#0052CC] hover:bg-[#DEEBFF] text-xs h-8"
                      onClick={() => setIsAddingDep(true)}
                    >
                      <Plus className="h-3.5 w-3.5 mr-1" />
                      Link dependency
                    </Button>
                  )}
                </div>

                {/* Section: Blocked By (This issue depends on) */}
                <div className="space-y-2">
                  <span className="text-xs font-bold uppercase text-[#5E6C84]">
                    Blocked By ({dependencies.length})
                  </span>

                  <div className="space-y-1.5">
                    {dependencies.map((dep) => {
                      const isDone = dep.status === "DONE";
                      return (
                        <div
                          key={dep.id}
                          className={`flex items-center justify-between rounded border p-2 text-sm ${
                            isDone
                              ? "bg-green-50 border-green-200"
                              : "bg-amber-50 border-amber-200"
                          }`}
                        >
                          <div className="flex items-center gap-2 min-w-0">
                            {isDone ? (
                              <CheckCircle2 className="h-4 w-4 text-green-600 shrink-0" />
                            ) : (
                              <AlertTriangle className="h-4 w-4 text-amber-600 shrink-0" />
                            )}
                            <span className="font-semibold text-xs text-[#172B4D]">
                              {dep.key || "TASK"}
                            </span>
                            <span className="truncate text-xs text-[#42526E]">
                              {dep.title}
                            </span>
                          </div>

                          <div className="flex items-center gap-2 shrink-0">
                            <Badge
                              className={`text-[10px] ${
                                isDone
                                  ? "bg-green-600 text-white"
                                  : "bg-amber-500 text-white"
                              }`}
                            >
                              {dep.status}
                            </Badge>
                            <Button
                              variant="ghost"
                              size="icon"
                              className="h-6 w-6 text-gray-400 hover:text-red-600"
                              onClick={() => handleRemoveDependency(dep.id)}
                            >
                              <X className="h-3.5 w-3.5" />
                            </Button>
                          </div>
                        </div>
                      );
                    })}

                    {dependencies.length === 0 && (
                      <p className="text-xs text-gray-500 italic">
                        No blocking dependencies linked.
                      </p>
                    )}
                  </div>
                </div>

                {/* Add Dependency Input Form */}
                {isAddingDep && (
                  <div className="rounded-md bg-[#F4F5F7] p-3 border border-[#DFE1E6] space-y-2">
                    <label className="text-xs font-semibold text-[#172B4D]">
                      Select an issue that must be done before this task:
                    </label>
                    <div className="flex gap-2">
                      <select
                        value={selectedDepId}
                        onChange={(e) => setSelectedDepId(e.target.value)}
                        className="flex-1 h-8 rounded border border-[#DFE1E6] bg-white px-2 text-xs text-[#172B4D] focus:ring-2 focus:ring-[#0052CC]"
                      >
                        <option value="">Select a task...</option>
                        {availableCandidates.map((c) => (
                          <option key={c.id} value={c.id}>
                            {c.key ? `[${c.key}] ` : ""}
                            {c.title} ({c.status})
                          </option>
                        ))}
                      </select>
                      <Button
                        size="sm"
                        className="h-8 bg-[#0052CC] text-white hover:bg-[#0747A6] text-xs"
                        onClick={handleAddDependency}
                        disabled={!selectedDepId || loading}
                      >
                        Link
                      </Button>
                      <Button
                        variant="ghost"
                        size="sm"
                        className="h-8 text-xs"
                        onClick={() => {
                          setIsAddingDep(false);
                          setSelectedDepId("");
                        }}
                      >
                        Cancel
                      </Button>
                    </div>
                  </div>
                )}

                {/* Section: Blocks (Issues waiting on this task) */}
                <div className="space-y-2 pt-2 border-t">
                  <span className="text-xs font-bold uppercase text-[#5E6C84]">
                    Blocks ({dependents.length})
                  </span>

                  <div className="space-y-1.5">
                    {dependents.map((dep) => (
                      <div
                        key={dep.id}
                        className="flex items-center justify-between rounded border border-[#DFE1E6] bg-[#F4F5F7] p-2 text-xs"
                      >
                        <div className="flex items-center gap-2 min-w-0">
                          <span className="font-semibold text-[#172B4D]">
                            {dep.key || "TASK"}
                          </span>
                          <span className="truncate text-[#42526E]">
                            {dep.title}
                          </span>
                        </div>
                        <Badge className="text-[10px] bg-gray-200 text-gray-800">
                          {dep.status}
                        </Badge>
                      </div>
                    ))}

                    {dependents.length === 0 && (
                      <p className="text-xs text-gray-500 italic">
                        No other issues are waiting on this task.
                      </p>
                    )}
                  </div>
                </div>
              </div>

              {/* =========================================================
                  WORKLOGS & TIME TRACKING HISTORY
                 ========================================================= */}
              <div className="rounded-lg border border-[#DFE1E6] bg-white p-4 space-y-3">
                <div className="flex items-center justify-between border-b pb-2">
                  <div className="flex items-center gap-2">
                    <Clock className="h-4 w-4 text-[#0052CC]" />
                    <h3 className="text-sm font-bold text-[#172B4D]">
                      Worklogs ({localIssue.timeLogs?.length || 0})
                    </h3>
                  </div>

                  <Button
                    size="sm"
                    variant="ghost"
                    className="text-[#0052CC] hover:bg-[#DEEBFF] text-xs h-8"
                    onClick={openLogTimeModal}
                  >
                    <Plus className="h-3.5 w-3.5 mr-1" />
                    Log work
                  </Button>
                </div>

                <div className="space-y-2">
                  {localIssue.timeLogs?.map((log: any) => (
                    <div
                      key={log.id}
                      className="flex items-start justify-between rounded border border-[#DFE1E6] bg-[#FAFBFC] p-2.5 text-xs group"
                    >
                      <div className="flex items-start gap-2.5 min-w-0">
                        <Avatar className="h-6 w-6 mt-0.5">
                          <AvatarFallback className="text-[9px] bg-blue-100 text-blue-800">
                            {log.userName?.[0] || "U"}
                          </AvatarFallback>
                        </Avatar>
                        <div>
                          <div className="flex items-center gap-2">
                            <span className="font-semibold text-[#172B4D]">
                              {log.userName || "User"}
                            </span>
                            <Badge className="text-[10px] bg-blue-50 text-blue-700 border-blue-200">
                              {formatMinutes(log.timeSpentMinutes)}
                            </Badge>
                            <span className="text-[10px] text-gray-400">
                              Work date: {log.workDate || "—"}
                            </span>
                          </div>
                          <p className="text-[#42526E] mt-1 whitespace-pre-wrap">
                            {log.description || "Logged work"}
                          </p>
                        </div>
                      </div>

                      {canManageWorkLog(log) && (
                        <div className="flex items-center gap-1">
                          <Button
                            variant="ghost"
                            size="icon"
                            className="h-6 w-6 text-gray-400 hover:text-[#0052CC] opacity-0 group-hover:opacity-100 transition-opacity"
                            onClick={() => openEditTimeLog(log)}
                            disabled={loading}
                            title="Edit work log"
                          >
                            <Pencil className="h-3.5 w-3.5" />
                          </Button>
                          <Button
                            variant="ghost"
                            size="icon"
                            className="h-6 w-6 text-gray-400 hover:text-red-600 opacity-0 group-hover:opacity-100 transition-opacity"
                            onClick={() => handleDeleteTimeLog(log.id)}
                            disabled={loading}
                            title="Delete work log"
                          >
                            <Trash2 className="h-3.5 w-3.5" />
                          </Button>
                        </div>
                      )}
                    </div>
                  ))}

                  {(!localIssue.timeLogs || localIssue.timeLogs.length === 0) && (
                    <p className="text-xs text-gray-500 italic py-1">
                      No work logged yet. Click "Log work" to record time spent on this issue.
                    </p>
                  )}
                </div>

                {/* Audit History Toggle & Section */}
                <div className="border-t border-[#DFE1E6] pt-3 mt-2">
                  <div className="flex items-center justify-between">
                    <button
                      type="button"
                      className="flex items-center gap-1.5 text-xs font-semibold text-[#0052CC] hover:underline"
                      onClick={() => setShowAuditHistory(!showAuditHistory)}
                    >
                      <History className="h-3.5 w-3.5" />
                      <span>Audit History ({timeLogAudits.length})</span>
                      <span className="text-[10px] text-gray-500">
                        {showAuditHistory ? "▲ Hide" : "▼ Show"}
                      </span>
                    </button>
                    {showAuditHistory && (
                      <Button
                        size="sm"
                        variant="ghost"
                        className="text-xs h-6 px-2 text-gray-500 hover:text-[#0052CC]"
                        onClick={() => localIssue?.id && fetchTimeLogAudits(localIssue.id)}
                        disabled={loadingAudits}
                        title="Refresh audit history"
                      >
                        Refresh
                      </Button>
                    )}
                  </div>

                  {showAuditHistory && (
                    <div className="mt-2.5 space-y-2">
                      {loadingAudits && (
                        <p className="text-xs text-gray-500 italic py-1">Loading audit history...</p>
                      )}
                      {auditError && (
                        <p className="text-xs text-red-500 py-1">{auditError}</p>
                      )}
                      {!loadingAudits && !auditError && timeLogAudits.length === 0 && (
                        <p className="text-xs text-gray-500 italic py-1">
                          No audit records found for this issue.
                        </p>
                      )}
                      {!loadingAudits &&
                        timeLogAudits.map((audit: any, index: number) => {
                          const actionUpper = (audit.action || "CREATE").toUpperCase();
                          const badgeColor =
                            actionUpper === "CREATE"
                              ? "bg-green-50 text-green-700 border-green-200"
                              : actionUpper === "EDIT"
                              ? "bg-amber-50 text-amber-700 border-amber-200"
                              : "bg-red-50 text-red-700 border-red-200";

                          return (
                            <div
                              key={audit.id || index}
                              className="rounded border border-[#DFE1E6] bg-[#FAFBFC] p-2.5 text-xs space-y-1"
                            >
                              <div className="flex items-center justify-between">
                                <div className="flex items-center gap-2">
                                  <Badge className={`text-[10px] font-semibold uppercase px-1.5 py-0.5 border ${badgeColor}`}>
                                    {actionUpper}
                                  </Badge>
                                  <span className="font-semibold text-[#172B4D]">
                                    {audit.userName || "User"}
                                  </span>
                                </div>
                                <span className="text-[10px] text-gray-400">
                                  {audit.timestamp
                                    ? new Date(audit.timestamp).toLocaleString()
                                    : "—"}
                                </span>
                              </div>

                              {actionUpper === "ISSUE_UPDATE" && (
                                <div className="text-[11px] text-[#42526E] pl-1 space-y-0.5">
                                  <div className="font-semibold">{audit.fieldName || "Issue field"} changed</div>
                                  <div>
                                    <span className="line-through text-gray-400 break-all">
                                      {audit.previousValue || "(empty)"}
                                    </span>{" "}
                                    → <strong className="break-all">{audit.newValue || "(empty)"}</strong>
                                  </div>
                                </div>
                              )}

                              {actionUpper === "CREATE" && (
                                <div className="text-[11px] text-[#42526E] pl-1">
                                  <span>
                                    Logged <strong>{formatMinutes(audit.newTimeSpentMinutes || 0)}</strong>
                                    {audit.newWorkDate && ` on ${audit.newWorkDate}`}
                                  </span>
                                  {audit.newDescription && (
                                    <p className="text-gray-600 italic mt-0.5">"{audit.newDescription}"</p>
                                  )}
                                </div>
                              )}

                              {actionUpper === "EDIT" && (
                                <div className="text-[11px] text-[#42526E] pl-1 space-y-0.5">
                                  <div>
                                    Time spent:{" "}
                                    <span className="line-through text-gray-400">
                                      {formatMinutes(audit.previousTimeSpentMinutes || 0)}
                                    </span>{" "}
                                    → <strong>{formatMinutes(audit.newTimeSpentMinutes || 0)}</strong>
                                  </div>
                                  {audit.previousWorkDate !== audit.newWorkDate && (
                                    <div>
                                      Date:{" "}
                                      <span className="line-through text-gray-400">
                                        {audit.previousWorkDate || "—"}
                                      </span>{" "}
                                      → <strong>{audit.newWorkDate || "—"}</strong>
                                    </div>
                                  )}
                                  {audit.previousDescription !== audit.newDescription && (
                                    <div>
                                      Description:{" "}
                                      <span className="text-gray-600 italic">
                                        "{audit.newDescription}"
                                      </span>
                                    </div>
                                  )}
                                </div>
                              )}

                              {actionUpper === "DELETE" && (
                                <div className="text-[11px] text-[#42526E] pl-1">
                                  <span>
                                    Deleted work log of{" "}
                                    <strong>{formatMinutes(audit.previousTimeSpentMinutes || 0)}</strong>
                                    {audit.previousWorkDate && ` from ${audit.previousWorkDate}`}
                                  </span>
                                  {audit.previousDescription && (
                                    <p className="text-gray-600 italic mt-0.5">"{audit.previousDescription}"</p>
                                  )}
                                </div>
                              )}
                            </div>
                          );
                        })}
                    </div>
                  )}
                </div>
              </div>

              {/* =========================================================
                  ATTACHMENTS SECTION
                 ========================================================= */}
              <div className="rounded-lg border border-[#DFE1E6] bg-white p-4 space-y-3">
                <div className="flex items-center justify-between border-b pb-2">
                  <div className="flex items-center gap-2">
                    <Paperclip className="h-4 w-4 text-[#0052CC]" />
                    <h3 className="text-sm font-bold text-[#172B4D]">
                      Attachments ({localIssue.attachments?.length || 0})
                    </h3>
                  </div>

                  <div>
                    <input
                      type="file"
                      ref={fileInputRef}
                      onChange={handleFileUpload}
                      className="hidden"
                      accept=".pdf,.png,.jpg,.jpeg,.docx"
                      disabled={uploadingAttachment}
                    />
                    <Button
                      size="sm"
                      variant="ghost"
                      className="text-[#0052CC] hover:bg-[#DEEBFF] text-xs h-8"
                      onClick={() => fileInputRef.current?.click()}
                      disabled={uploadingAttachment}
                    >
                      <Plus className="h-3.5 w-3.5 mr-1" />
                      {uploadingAttachment ? "Uploading..." : "Add attachment"}
                    </Button>
                  </div>
                </div>

                {attachmentError && (
                  <div className="rounded bg-red-50 p-2 text-xs text-red-600 border border-red-200">
                    {attachmentError}
                  </div>
                )}

                <div className="space-y-2">
                  {localIssue.attachments?.map((att: any) => (
                    <div
                      key={att.id}
                      className="flex items-center justify-between rounded border border-[#DFE1E6] bg-[#FAFBFC] p-2.5 text-xs group hover:bg-[#F4F5F7] transition-colors"
                    >
                      <div className="flex items-center gap-2.5 min-w-0 flex-1 mr-2">
                        {getFileIcon(att.fileType, att.originalFilename)}
                        <div className="min-w-0 flex-1">
                          <p
                            className="font-medium text-[#172B4D] truncate cursor-pointer hover:underline"
                            title={att.originalFilename}
                            onClick={() => {
                              const fileName = (att.originalFilename || "").toLowerCase();
                              const fileType = (att.fileType || "").toLowerCase();
                              const isImage = fileType.startsWith("image/") || /\.(png|jpe?g)$/i.test(fileName);
                              if (fileName.endsWith(".pdf") || fileType.includes("pdf") || fileName.endsWith(".docx") || fileType.includes("officedocument") || isImage) {
                                handlePreviewAttachment(att);
                              } else {
                                handleDownloadAttachment(att);
                              }
                            }}
                          >
                            {att.originalFilename}
                          </p>
                          <div className="flex items-center gap-2 text-[10px] text-gray-500 mt-0.5">
                            <span>{formatFileSize(att.fileSize)}</span>
                            <span>•</span>
                            <span>Uploaded by {att.uploaderName || "User"}</span>
                            {att.uploadedAt && (
                              <>
                                <span>•</span>
                                <span>{new Date(att.uploadedAt).toLocaleDateString()}</span>
                              </>
                            )}
                          </div>
                        </div>
                      </div>

                      <div className="flex items-center gap-1">
                        <Button
                          variant="ghost"
                          size="icon"
                          className="h-7 w-7 text-gray-500 hover:text-[#0052CC]"
                          onClick={() => handleDownloadAttachment(att)}
                          disabled={downloadingAttId === att.id}
                          title="Download attachment"
                        >
                          <Download className="h-3.5 w-3.5" />
                        </Button>

                        {canManageAttachment(att) && (
                          <Button
                            variant="ghost"
                            size="icon"
                            className="h-7 w-7 text-gray-400 hover:text-red-600 opacity-0 group-hover:opacity-100 transition-opacity"
                            onClick={() => handleDeleteAttachment(att.id)}
                            disabled={deletingAttId === att.id}
                            title="Delete attachment"
                          >
                            <Trash2 className="h-3.5 w-3.5" />
                          </Button>
                        )}
                      </div>
                    </div>
                  ))}

                  {(!localIssue.attachments || localIssue.attachments.length === 0) && !uploadingAttachment && (
                    <p className="text-xs text-gray-500 italic py-1">
                      No attachments yet. Supported formats: PDF, PNG, JPG, DOCX (up to 10 MB).
                    </p>
                  )}

                  {uploadingAttachment && (
                    <div className="flex items-center gap-2 text-xs text-[#0052CC] py-1">
                      <div className="h-3 w-3 animate-spin rounded-full border-2 border-[#0052CC] border-t-transparent" />
                      <span>Uploading attachment...</span>
                    </div>
                  )}
                </div>
              </div>

              {/* =========================================================
                  COMMENTS SECTION
                 ========================================================= */}
              <div className="space-y-3">
                <h3 className="text-sm font-bold text-[#172B4D]">
                  Activity & Comments ({localIssue.comments?.length || 0})
                </h3>

                <div className="space-y-2">
                  {localIssue.comments?.map((comment: string, index: number) => (
                    <div
                      key={index}
                      className="rounded-md border border-[#DFE1E6] bg-[#F4F5F7] p-3 text-xs text-[#172B4D] whitespace-pre-wrap"
                    >
                      {comment}
                    </div>
                  ))}
                  {(!localIssue.comments ||
                    localIssue.comments.length === 0) && (
                    <p className="text-xs text-gray-500 italic">
                      No comments yet.
                    </p>
                  )}
                </div>

                <div className="flex gap-2 pt-2">
                  <Avatar className="h-7 w-7">
                    <AvatarImage src={user?.avatar} />
                    <AvatarFallback className="text-xs">ME</AvatarFallback>
                  </Avatar>
                  <div className="flex-1 space-y-2">
                    <Textarea
                      placeholder="Add a comment..."
                      value={commentText}
                      onChange={(e) => setCommentText(e.target.value)}
                      className="min-h-[70px] text-xs border-[#DFE1E6] focus-visible:ring-[#0052CC]"
                    />
                    <div className="flex justify-end">
                      <Button
                        size="sm"
                        className="bg-[#0052CC] text-white hover:bg-[#0747A6] text-xs"
                        disabled={!commentText.trim() || loading}
                        onClick={saveComment}
                      >
                        Save Comment
                      </Button>
                    </div>
                  </div>
                </div>
              </div>
            </div>

            {/* Sidebar Column */}
            <div className="w-full md:w-[260px] p-6 border-t md:border-t-0 md:border-l bg-[#FAFBFC] space-y-5">
              {/* Status Selector */}
              <div>
                <label className="text-xs font-bold uppercase text-[#5E6C84] mb-1 block">
                  Status
                </label>
                <select
                  value={localIssue.status}
                  onChange={(e) => handleStatusChange(e.target.value)}
                  disabled={loading}
                  className="w-full h-9 rounded border border-[#DFE1E6] bg-white px-2.5 text-xs font-semibold text-[#172B4D] focus:ring-2 focus:ring-[#0052CC]"
                >
                  <option value="TODO">To Do</option>
                  <option value="IN_PROGRESS">In Progress</option>
                  <option value="DONE">Done</option>
                </select>
              </div>

              {/* Sprint Selector */}
              <div>
                <label className="text-xs font-bold uppercase text-[#5E6C84] mb-1 block">
                  Sprint
                </label>
                {localIssue.type === "SUBTASK" ? (
                  <p className="text-xs text-[#5E6C84]">
                    Inherits sprint from parent issue.
                  </p>
                ) : (
                  <select
                    value={localIssue.sprintId || ""}
                    onChange={(e) => handleSprintChange(e.target.value)}
                    disabled={loading}
                    className="w-full h-9 rounded border border-[#DFE1E6] bg-white px-2.5 text-xs font-semibold text-[#172B4D] focus:ring-2 focus:ring-[#0052CC]"
                  >
                    <option value="">Backlog (no sprint)</option>
                    {availableSprints.map((sprint) => (
                      <option key={sprint.id} value={sprint.id}>
                        {sprint.name || "Untitled sprint"}
                      </option>
                    ))}
                  </select>
                )}
              </div>

              {/* Due Date */}
              <div>
                <label className="text-xs font-bold uppercase text-[#5E6C84] mb-2 block">
                  Due Date
                </label>

                {localIssue.dueDate ? (
                  <div className="space-y-2">
                    <div className="text-sm font-medium text-[#172B4D]">
                      {new Date(`${localIssue.dueDate}T00:00:00`).toLocaleDateString()}
                    </div>

                    {(() => {
                      const dueStatus = getDueDateStatus(
                        localIssue.dueDate,
                        localIssue.status
                      );

                      const statusClasses: Record<string, string> = {
                        Completed: "bg-green-100 text-green-800",
                        Overdue: "bg-red-100 text-red-800",
                        "Due Today": "bg-orange-100 text-orange-800",
                        "Due Soon": "bg-amber-100 text-amber-800",
                        "On Track": "bg-blue-100 text-blue-800",
                      };

                      return (
                        <Badge className={statusClasses[dueStatus || "On Track"]}>
                          {dueStatus}
                        </Badge>
                      );
                    })()}
                  </div>
                ) : (
                  <p className="text-xs text-gray-500">No due date set</p>
                )}
              </div>
              {/* Priority Selector */}
              <div>
                <label className="text-xs font-bold uppercase text-[#5E6C84] mb-1 block">
                  Priority
                </label>
                <select
                  value={localIssue.priority}
                  onChange={(e) => handlePriorityChange(e.target.value)}
                  disabled={loading}
                  className="w-full h-9 rounded border border-[#DFE1E6] bg-white px-2.5 text-xs text-[#172B4D] focus:ring-2 focus:ring-[#0052CC]"
                >
                  <option value="LOW">Low</option>
                  <option value="MEDIUM">Medium</option>
                  <option value="HIGH">High</option>
                </select>
              </div>

              {/* Issue Type */}
              <div>
                <label className="text-xs font-bold uppercase text-[#5E6C84] mb-1 block">
                  Type
                </label>
                <div className="flex items-center gap-2 text-xs font-semibold text-[#172B4D] bg-white border border-[#DFE1E6] rounded p-2">
                  <span>{typeIcons[localIssue.type] || "•"}</span>
                  <span>{localIssue.type}</span>
                </div>
              </div>

              {/* Assignee */}
              <div>
                <label className="text-xs font-bold uppercase text-[#5E6C84] mb-1 block">
                  Assignee
                </label>
                <div className="relative">
                  <select
                    value={localIssue.assigneeId || ""}
                    onChange={(e) => handleAssigneeChange(e.target.value)}
                    disabled={isUpdatingAssignee || loading}
                    className="w-full text-xs font-medium text-[#172B4D] bg-white border border-[#DFE1E6] rounded p-2 pr-8 appearance-none focus:outline-none focus:ring-2 focus:ring-[#0052CC] cursor-pointer hover:bg-gray-50 transition-colors disabled:opacity-50"
                  >
                    <option value="">Unassigned</option>
                    {projectMembers.map((member) => (
                      <option key={member.id} value={member.id}>
                        {member.name || member.email} ({member.email})
                      </option>
                    ))}
                  </select>
                  <div className="pointer-events-none absolute inset-y-0 right-0 flex items-center px-2 text-gray-500">
                    <ChevronDown className="h-3.5 w-3.5" />
                  </div>
                </div>

                {assignee && (
                  <div className="mt-2 flex items-center gap-2 bg-white border border-[#DFE1E6] rounded p-2">
                    <Avatar className="h-6 w-6">
                      <AvatarImage src={assignee.avatar} />
                      <AvatarFallback className="text-[10px]">
                        {assignee.name?.[0] || "U"}
                      </AvatarFallback>
                    </Avatar>
                    <div className="min-w-0 flex-1">
                      <div className="text-xs font-medium text-[#172B4D] truncate">
                        {assignee.name}
                      </div>
                      <div className="text-[11px] text-[#5E6C84] truncate">
                        {assignee.email}
                      </div>
                    </div>
                  </div>
                )}
              </div>

              {/* =========================================================
                  SIDEBAR TIME TRACKING WIDGET
                 ========================================================= */}
              <div className="rounded border border-[#DFE1E6] bg-white p-3 space-y-2.5">
                <div className="flex items-center justify-between">
                  <div className="flex items-center gap-1.5 text-xs font-bold uppercase text-[#5E6C84]">
                    <Clock className="h-3.5 w-3.5 text-[#0052CC]" />
                    <span>Time Tracking</span>
                  </div>
                  <Button
                    variant="ghost"
                    size="icon"
                    className="h-6 w-6 text-gray-400 hover:text-[#0052CC]"
                    onClick={openEstimateModal}
                    title="Edit Estimate"
                  >
                    <Pencil className="h-3 w-3" />
                  </Button>
                </div>

                {/* Progress bar */}
                <div className="w-full bg-gray-200 h-2 rounded-full overflow-hidden">
                  <div
                    className="bg-[#0052CC] h-2 transition-all duration-300"
                    style={{ width: `${spentPercent}%` }}
                  />
                </div>

                <div className="text-[11px] space-y-1 text-[#42526E]">
                  <div className="flex justify-between">
                    <span className="text-[#5E6C84]">Logged:</span>
                    <span className="font-semibold text-[#172B4D]">
                      {formatMinutes(timeSpent)} ({spentPercent}%)
                    </span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-[#5E6C84]">Remaining:</span>
                    <span className="font-semibold text-[#172B4D]">
                      {formatMinutes(remaining)}
                    </span>
                  </div>
                  <div className="flex justify-between border-t pt-1">
                    <span className="text-[#5E6C84]">Original:</span>
                    <span className="font-medium">
                      {formatMinutes(original)}
                    </span>
                  </div>
                </div>

                <Button
                  size="sm"
                  variant="outline"
                  className="w-full text-xs h-7 text-[#0052CC] border-[#0052CC] hover:bg-[#DEEBFF] mt-1"
                  onClick={openLogTimeModal}
                >
                  <Clock className="h-3 w-3 mr-1" />
                  Log Time
                </Button>
              </div>

              {/* Dates */}
              <div className="border-t pt-4 text-[11px] text-[#5E6C84] space-y-1.5">
                <div className="flex justify-between">
                  <span>Created:</span>
                  <span>
                    {localIssue.createdAt
                      ? new Date(localIssue.createdAt).toLocaleDateString()
                      : "—"}
                  </span>
                </div>
                <div className="flex justify-between">
                  <span>Updated:</span>
                  <span>
                    {localIssue.updatedAt
                      ? new Date(localIssue.updatedAt).toLocaleDateString()
                      : "—"}
                  </span>
                </div>
              </div>
            </div>
          </div>
        )}

        {/* =========================================================
            MODAL: LOG TIME WORKLOG
           ========================================================= */}
        {showLogTimeModal && (
          <Dialog open={showLogTimeModal} onOpenChange={setShowLogTimeModal}>
            <DialogContent className="max-w-md">
              <DialogHeader>
                <DialogTitle className="text-base font-bold text-[#172B4D] flex items-center gap-2">
                  <Clock className="h-4 w-4 text-[#0052CC]" />
                  Log Work on {localIssue?.key || "Issue"}
                </DialogTitle>
                <DialogDescription className="text-xs text-[#5E6C84]">
                  Record hours or minutes spent working on this task.
                </DialogDescription>
              </DialogHeader>

              <form onSubmit={handleLogWork} className="space-y-3.5 pt-2">
                <div>
                  <label className="text-xs font-semibold text-[#172B4D] block mb-1">
                    Time Spent * (e.g., 2h, 30m, 1h 30m, 45)
                  </label>
                  <Input
                    autoFocus
                    placeholder="e.g., 2h 30m"
                    value={timeSpentInput}
                    onChange={(e) => {
                      const val = e.target.value;
                      setTimeSpentInput(val);
                      if (logWorkError) {
                        const check = validateTimeInput(val, {
                          fieldName: "Time spent",
                          allowZero: false,
                          required: true,
                        });
                        if (check.isValid) {
                          setLogWorkError("");
                        } else {
                          setLogWorkError(check.errorMessage || "Invalid time spent");
                        }
                      }
                    }}
                    required
                    className={`h-8 text-xs border-[#DFE1E6] focus-visible:ring-[#0052CC] ${
                      logWorkError ? "border-red-500 focus-visible:ring-red-500" : ""
                    }`}
                  />
                  {logWorkError && (
                    <p className="text-[11px] text-red-600 mt-1 flex items-center gap-1 font-medium">
                      <AlertCircle className="h-3 w-3 shrink-0" />
                      {logWorkError}
                    </p>
                  )}
                  {!logWorkError && timeSpentInput.trim() && (
                    (() => {
                      const check = validateTimeInput(timeSpentInput, {
                        fieldName: "Time spent",
                        allowZero: false,
                        required: true,
                      });
                      if (check.isValid) {
                        return (
                          <p className="text-[11px] text-blue-600 mt-0.5">
                            Will record: {formatMinutes(check.minutes)}
                          </p>
                        );
                      }
                      return null;
                    })()
                  )}
                </div>

                <div>
                  <label className="text-xs font-semibold text-[#172B4D] block mb-1">
                    Work Date *
                  </label>
                  <Input
                    type="date"
                    value={workDateInput}
                    max={getTodayDate()}
                    onChange={(e) => setWorkDateInput(e.target.value)}
                    required
                    className="h-8 text-xs border-[#DFE1E6]"
                  />
                </div>

                <div>
                  <label className="text-xs font-semibold text-[#172B4D] block mb-1">
                    Remaining Estimate
                  </label>
                  <div className="space-y-1.5 text-xs text-[#42526E]">
                    <label className="flex items-center gap-2 cursor-pointer">
                      <input
                        type="radio"
                        name="remOption"
                        checked={remainingOption === "auto"}
                        onChange={() => setRemainingOption("auto")}
                        className="text-[#0052CC]"
                      />
                      <span>Automatically reduce by logged time</span>
                    </label>
                    <label className="flex items-center gap-2 cursor-pointer">
                      <input
                        type="radio"
                        name="remOption"
                        checked={remainingOption === "leave"}
                        onChange={() => setRemainingOption("leave")}
                        className="text-[#0052CC]"
                      />
                      <span>Leave remaining estimate unchanged ({formatMinutes(remaining)})</span>
                    </label>
                    <label className="flex items-center gap-2 cursor-pointer">
                      <input
                        type="radio"
                        name="remOption"
                        checked={remainingOption === "custom"}
                        onChange={() => setRemainingOption("custom")}
                        className="text-[#0052CC]"
                      />
                      <span>Set custom remaining estimate</span>
                    </label>
                  </div>

                  {remainingOption === "custom" && (
                    <div className="mt-2 pl-5">
                      <Input
                        placeholder="e.g., 3h, 45m"
                        value={customRemainingInput}
                        onChange={(e) => {
                          const val = e.target.value;
                          setCustomRemainingInput(val);
                          if (customRemainingError) {
                            const check = validateTimeInput(val, {
                              fieldName: "Remaining estimate",
                              allowZero: true,
                              required: true,
                            });
                            if (check.isValid) {
                              setCustomRemainingError("");
                            } else {
                              setCustomRemainingError(check.errorMessage || "Invalid remaining estimate");
                            }
                          }
                        }}
                        className={`h-7 text-xs border-[#DFE1E6] ${
                          customRemainingError ? "border-red-500" : ""
                        }`}
                      />
                      {customRemainingError && (
                        <p className="text-[11px] text-red-600 mt-1 flex items-center gap-1 font-medium">
                          <AlertCircle className="h-3 w-3 shrink-0" />
                          {customRemainingError}
                        </p>
                      )}
                    </div>
                  )}
                </div>

                <div>
                  <label className="text-xs font-semibold text-[#172B4D] block mb-1">
                    Work Description
                  </label>
                  <Textarea
                    placeholder="Describe what was accomplished..."
                    value={worklogDescription}
                    onChange={(e) => setWorklogDescription(e.target.value)}
                    className="min-h-[70px] text-xs border-[#DFE1E6] resize-none"
                  />
                </div>

                <div className="flex justify-end gap-2 pt-2 border-t">
                  <Button
                    type="button"
                    variant="ghost"
                    size="sm"
                    className="text-xs h-8"
                    onClick={() => setShowLogTimeModal(false)}
                  >
                    Cancel
                  </Button>
                  <Button
                    type="submit"
                    size="sm"
                    className="bg-[#0052CC] text-white hover:bg-[#0747A6] text-xs h-8"
                    disabled={!timeSpentInput.trim() || loading}
                  >
                    Log Work
                  </Button>
                </div>
              </form>
            </DialogContent>
          </Dialog>
        )}

        {editingTimeLog && (
          <Dialog
            open={!!editingTimeLog}
            onOpenChange={(open) => !open && setEditingTimeLog(null)}
          >
            <DialogContent className="max-w-md">
              <DialogHeader>
                <DialogTitle className="text-base font-bold text-[#172B4D] flex items-center gap-2">
                  <Pencil className="h-4 w-4 text-[#0052CC]" />
                  Edit Work Log
                </DialogTitle>
                <DialogDescription className="text-xs text-[#5E6C84]">
                  Update the duration, work date, and description.
                </DialogDescription>
              </DialogHeader>
              <form onSubmit={handleUpdateTimeLog} className="space-y-3.5 pt-2">
                <div>
                  <label className="text-xs font-semibold text-[#172B4D] block mb-1">
                    Time Spent *
                  </label>
                  <Input
                    value={editTimeSpentInput}
                    onChange={(e) => {
                      const val = e.target.value;
                      setEditTimeSpentInput(val);
                      if (editTimeLogError) {
                        const check = validateTimeInput(val, {
                          fieldName: "Time spent",
                          allowZero: false,
                          required: true,
                        });
                        if (check.isValid) setEditTimeLogError("");
                        else setEditTimeLogError(check.errorMessage || "Invalid time spent");
                      }
                    }}
                    required
                    className={`h-8 text-xs border-[#DFE1E6] ${
                      editTimeLogError ? "border-red-500 focus-visible:ring-red-500" : ""
                    }`}
                  />
                  {editTimeLogError && (
                    <p className="text-[11px] text-red-600 mt-1 flex items-center gap-1 font-medium">
                      <AlertCircle className="h-3 w-3 shrink-0" />
                      {editTimeLogError}
                    </p>
                  )}
                </div>
                <div>
                  <label className="text-xs font-semibold text-[#172B4D] block mb-1">
                    Work Date *
                  </label>
                  <Input
                    type="date"
                    value={editWorkDateInput}
                    max={getTodayDate()}
                    onChange={(e) => setEditWorkDateInput(e.target.value)}
                    required
                    className="h-8 text-xs border-[#DFE1E6]"
                  />
                </div>
                <div>
                  <label className="text-xs font-semibold text-[#172B4D] block mb-1">
                    Work Description
                  </label>
                  <Textarea
                    value={editWorklogDescription}
                    onChange={(e) => setEditWorklogDescription(e.target.value)}
                    className="min-h-[70px] text-xs border-[#DFE1E6] resize-none"
                  />
                </div>
                <div className="flex justify-end gap-2 pt-2 border-t">
                  <Button
                    type="button"
                    variant="ghost"
                    size="sm"
                    className="text-xs h-8"
                    onClick={() => setEditingTimeLog(null)}
                  >
                    Cancel
                  </Button>
                  <Button
                    type="submit"
                    size="sm"
                    className="bg-[#0052CC] text-white hover:bg-[#0747A6] text-xs h-8"
                    disabled={loading || !editTimeSpentInput.trim() || !editWorkDateInput}
                  >
                    Save Work Log
                  </Button>
                </div>
              </form>
            </DialogContent>
          </Dialog>
        )}

        {/* =========================================================
            MODAL: EDIT ESTIMATE
           ========================================================= */}
        {showEstimateModal && (
          <Dialog open={showEstimateModal} onOpenChange={setShowEstimateModal}>
            <DialogContent className="max-w-sm">
              <DialogHeader>
                <DialogTitle className="text-base font-bold text-[#172B4D] flex items-center gap-2">
                  <Pencil className="h-4 w-4 text-[#0052CC]" />
                  Edit Estimates
                </DialogTitle>
                <DialogDescription className="text-xs text-[#5E6C84]">
                  Update original and remaining estimates for this issue.
                </DialogDescription>
              </DialogHeader>

              <form onSubmit={handleSaveEstimate} className="space-y-3 pt-2">
                {estimateModalError && (
                  <div className="p-2 text-xs text-red-700 bg-red-50 border border-red-200 rounded flex items-center gap-1.5">
                    <AlertCircle className="h-3.5 w-3.5 shrink-0 text-red-600" />
                    <span>{estimateModalError}</span>
                  </div>
                )}

                <div>
                  <label className="text-xs font-semibold text-[#172B4D] block mb-1">
                    Original Estimate (e.g. 8h, 2d, 120m)
                  </label>
                  <Input
                    placeholder="e.g., 8h"
                    value={originalEstimateInput}
                    onChange={(e) => {
                      const val = e.target.value;
                      setOriginalEstimateInput(val);
                      if (originalEstimateError) {
                        const check = validateTimeInput(val, {
                          fieldName: "Original estimate",
                          allowZero: true,
                          required: false,
                        });
                        if (check.isValid) {
                          setOriginalEstimateError("");
                        } else {
                          setOriginalEstimateError(check.errorMessage || "Original estimate cannot be negative.");
                        }
                      }
                    }}
                    className={`h-8 text-xs border-[#DFE1E6] ${
                      originalEstimateError ? "border-red-500 focus-visible:ring-red-500" : ""
                    }`}
                  />
                  {originalEstimateError && (
                    <p className="text-[11px] text-red-600 mt-1 flex items-center gap-1 font-medium">
                      <AlertCircle className="h-3 w-3 shrink-0" />
                      {originalEstimateError}
                    </p>
                  )}
                </div>

                <div>
                  <label className="text-xs font-semibold text-[#172B4D] block mb-1">
                    Remaining Estimate (e.g. 6h, 30m)
                  </label>
                  <Input
                    placeholder="e.g., 6h"
                    value={editRemainingInput}
                    onChange={(e) => {
                      const val = e.target.value;
                      setEditRemainingInput(val);
                      if (remainingEstimateError) {
                        const check = validateTimeInput(val, {
                          fieldName: "Remaining estimate",
                          allowZero: true,
                          required: false,
                        });
                        if (check.isValid) {
                          setRemainingEstimateError("");
                        } else {
                          setRemainingEstimateError(check.errorMessage || "Remaining estimate cannot be negative.");
                        }
                      }
                    }}
                    className={`h-8 text-xs border-[#DFE1E6] ${
                      remainingEstimateError ? "border-red-500 focus-visible:ring-red-500" : ""
                    }`}
                  />
                  {remainingEstimateError && (
                    <p className="text-[11px] text-red-600 mt-1 flex items-center gap-1 font-medium">
                      <AlertCircle className="h-3 w-3 shrink-0" />
                      {remainingEstimateError}
                    </p>
                  )}
                </div>

                <div className="flex justify-end gap-2 pt-2 border-t">
                  <Button
                    type="button"
                    variant="ghost"
                    size="sm"
                    className="text-xs h-8"
                    onClick={() => setShowEstimateModal(false)}
                  >
                    Cancel
                  </Button>
                  <Button
                    type="submit"
                    size="sm"
                    className="bg-[#0052CC] text-white hover:bg-[#0747A6] text-xs h-8"
                    disabled={loading}
                  >
                    Save Estimate
                  </Button>
                </div>
              </form>
            </DialogContent>
          </Dialog>
        )}

        <Dialog
          open={!!previewAttachment}
          onOpenChange={(open) => !open && handleCloseAttachmentPreview()}
        >
          <DialogContent className="w-[95vw] max-w-5xl h-[85vh] flex flex-col">
            <DialogHeader>
              <DialogTitle className="text-sm font-semibold text-[#172B4D]">
                {previewAttachment?.name || "PDF Preview"}
              </DialogTitle>
              <DialogDescription className="text-xs text-[#5E6C84]">
                {previewAttachment?.type === "docx"
                  ? "Word document text preview"
                  : previewAttachment?.type === "image"
                    ? "Image attachment preview"
                    : "PDF attachment preview"}
              </DialogDescription>
            </DialogHeader>
            {previewAttachment?.type === "pdf" && (
              <iframe
                src={previewAttachment.url}
                title={previewAttachment.name}
                className="w-full flex-1 min-h-0 rounded border border-[#DFE1E6]"
              />
            )}
            {previewAttachment?.type === "image" && (
              <div className="w-full flex-1 min-h-0 overflow-auto rounded border border-[#DFE1E6] bg-[#F4F5F7] p-3 flex items-center justify-center">
                <img
                  src={previewAttachment.url}
                  alt={previewAttachment.name}
                  className="max-w-full max-h-full object-contain"
                />
              </div>
            )}
            {previewAttachment?.type === "docx" && (
              <div className="w-full flex-1 min-h-0 overflow-auto rounded border border-[#DFE1E6] bg-white p-5 text-sm leading-6 text-[#172B4D] whitespace-pre-wrap">
                {previewAttachment.text}
              </div>
            )}
            <div className="flex justify-end">
              <Button type="button" variant="outline" size="sm" onClick={handleCloseAttachmentPreview}>
                Close
              </Button>
            </div>
          </DialogContent>
        </Dialog>

        {/* Delete Confirmation Modal */}
        <Dialog open={showDeleteConfirm} onOpenChange={setShowDeleteConfirm}>
          <DialogContent className="sm:max-w-md">
            <DialogHeader>
              <DialogTitle className="flex items-center gap-2 text-red-600">
                <Trash2 className="h-5 w-5" />
                Delete Issue {localIssue?.key}?
              </DialogTitle>
              <DialogDescription className="text-sm text-[#5E6C84] pt-2">
                Are you sure you want to delete <span className="font-semibold text-[#172B4D]">{localIssue?.title}</span>? This action cannot be undone.
              </DialogDescription>
            </DialogHeader>
            {subtasks && subtasks.length > 0 && (
              <div className="p-3 rounded-md bg-amber-50 border border-amber-200 text-xs text-amber-800">
                <span className="font-bold">Note:</span> This issue currently has {subtasks.length} subtask(s). Under Jira workflow rules, subtasks must be removed or reassigned before deleting a parent issue.
              </div>
            )}
            <div className="flex justify-end gap-2 pt-4">
              <Button
                variant="outline"
                size="sm"
                disabled={isDeleting}
                onClick={() => setShowDeleteConfirm(false)}
              >
                Cancel
              </Button>
              <Button
                variant="destructive"
                size="sm"
                disabled={isDeleting}
                onClick={handleDeleteIssue}
                className="bg-red-600 hover:bg-red-700 text-white"
              >
                {isDeleting ? "Deleting..." : "Delete"}
              </Button>
            </div>
          </DialogContent>
        </Dialog>
      </DialogContent>
    </Dialog>
  );
};

export default IssueModel;
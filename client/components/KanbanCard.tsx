"use client";

import React, { useEffect, useState } from "react";
import { useSortable } from "@dnd-kit/sortable";
import { CSS } from "@dnd-kit/utilities";
import { Badge } from "./ui/badge";
import { Avatar, AvatarFallback, AvatarImage } from "./ui/avatar";
import axiosInstance from "@/lib/Axiosinstance";
import { AlertTriangle, Clock, GitBranch, CalendarDays } from "lucide-react";
import { formatMinutes } from "@/lib/timeUtils";

interface KanbanCardProps {
  issue: any;
  isOverlay?: boolean;
  isBlocked?: boolean;
  onClick?: () => void;
}

const priorityColors: Record<string, string> = {
  HIGH: "bg-red-100 text-red-800",
  MEDIUM: "bg-yellow-100 text-yellow-800",
  LOW: "bg-green-100 text-green-800",
};

const issueTypeColors: Record<string, string> = {
  BUG: "bg-red-500",
  TASK: "bg-blue-500",
  STORY: "bg-purple-500",
  SUBTASK: "bg-teal-500",
};

const getTodayDate = () => {
  const date = new Date();
  date.setMinutes(date.getMinutes() - date.getTimezoneOffset());
  return date.toISOString().slice(0, 10);
};

const getDueDateStatus = (dueDate?: string, status?: string) => {
  if (!dueDate) return null;

  const normalizedStatus = status?.trim().toUpperCase();

  if (normalizedStatus === "DONE" || normalizedStatus === "COMPLETED") {
    return "Completed";
  }

  const today = getTodayDate();
  const soonDate = new Date(`${today}T00:00:00`);
  soonDate.setDate(soonDate.getDate() + 3);

  const soon = [
    soonDate.getFullYear(),
    String(soonDate.getMonth() + 1).padStart(2, "0"),
    String(soonDate.getDate()).padStart(2, "0"),
  ].join("-");

  if (dueDate < today) return "Overdue";
  if (dueDate <= soon) return "Due Soon";

  return "On Track";
};

const dueDateStatusColors: Record<string, string> = {
  "On Track": "bg-green-50 text-green-700 border-green-200",
  "Due Soon": "bg-yellow-50 text-yellow-700 border-yellow-200",
  "Overdue": "bg-red-50 text-red-700 border-red-200",
  "Completed": "bg-blue-50 text-blue-700 border-blue-200",
};

const KanbanCard = ({
  issue,
  isOverlay = false,
  isBlocked = false,
  onClick,
}: KanbanCardProps) => {
  const [assignee, setAssignee] = useState<any>(null);

  // useSortable ONLY for real cards, not overlay
  const sortable = !isOverlay ? useSortable({ id: issue.id }) : null;

  const style = sortable
    ? {
        transform: CSS.Transform.toString(sortable.transform),
        transition: sortable.transition,
        opacity: sortable.isDragging ? 0.4 : 1,
      }
    : undefined;

  /* =====================
     Fetch assignee by ID
  ===================== */
  useEffect(() => {
    if (!issue?.assigneeId || isOverlay) return;

    const fetchAssignee = async () => {
      try {
        const res = await axiosInstance.get(`/api/users/${issue.assigneeId}`);
        setAssignee(res.data);
      } catch (err) {
        console.error("Failed to load assignee", err);
      }
    };

    fetchAssignee();
  }, [issue?.assigneeId, isOverlay]);

  return (
    <div
      ref={sortable?.setNodeRef}
      style={style}
      {...sortable?.attributes}
      {...sortable?.listeners}
      onClick={(e) => {
        e.stopPropagation(); // prevents drag-click conflict
        onClick?.();
      }}
      className={`rounded border bg-white p-3 shadow-sm transition-colors ${
        isOverlay
          ? "shadow-lg border-[#0052CC]"
          : "hover:bg-[#F4F5F7] cursor-pointer"
      } ${isBlocked ? "border-amber-300 bg-amber-50/20" : ""}`}
    >
      {/* Title */}
      <p className="text-sm font-medium text-[#172B4D] mb-3 leading-tight">
        {issue.title}
      </p>

      {/* Meta */}
      <div className="flex items-center justify-between mb-2">
        <div className="flex items-center gap-2">
          <div
            className={`h-4 w-4 rounded ${
              issueTypeColors[issue.type] || "bg-blue-500"
            }`}
          />
          <span className="text-[11px] font-bold text-[#5E6C84]">
            {issue.key}
          </span>
          {issue.type === "SUBTASK" && (
            <span className="text-[9px] font-semibold text-teal-700 bg-teal-50 border border-teal-200 px-1 rounded flex items-center gap-0.5">
              <GitBranch className="h-2.5 w-2.5" />
              Subtask
            </span>
          )}
        </div>

        <Badge className={`text-xs ${priorityColors[issue.priority]}`}>
          {issue.priority}
        </Badge>
      </div>

      {/* Due Date */}
      {issue.dueDate && (
        <div className="flex items-center justify-between mb-2 gap-2">
          <span className="flex items-center gap-1 text-[10px] text-[#5E6C84]">
            <CalendarDays className="h-3 w-3" />
            {(() => {
              const [year, month, day] = issue.dueDate.split("-").map(Number);
              return new Date(year, month - 1, day).toLocaleDateString();
            })()}
          </span>

          {(() => {
            const dueStatus = getDueDateStatus(issue.dueDate, issue.status);

            return dueStatus ? (
              <span
                className={`text-[10px] font-semibold px-1.5 py-0.5 rounded border ${
                  dueDateStatusColors[dueStatus]
                }`}
              >
                {dueStatus}
              </span>
            ) : null;
          })()}
        </div>
      )}
      {/* Blocked Indicator, Time Tracking & Assignee Footer */}
      <div className="flex items-center justify-between mt-2 pt-1 gap-2">
        <div className="flex items-center gap-1.5 flex-wrap">
          {isBlocked && (
            <span className="text-[10px] font-semibold text-amber-700 bg-amber-100 border border-amber-300 px-1.5 py-0.5 rounded flex items-center gap-1">
              <AlertTriangle className="h-3 w-3 text-amber-600" />
              Blocked
            </span>
          )}

          {((issue.timeSpentMinutes ?? 0) > 0 || (issue.originalEstimateMinutes ?? 0) > 0) && (
            <span
              className="text-[10px] text-[#5E6C84] bg-[#F4F5F7] border border-[#DFE1E6] px-1.5 py-0.5 rounded flex items-center gap-1"
              title={`Logged: ${formatMinutes(issue.timeSpentMinutes)} / Estimate: ${formatMinutes(issue.originalEstimateMinutes)}`}
            >
              <Clock className="h-2.5 w-2.5 text-[#0052CC]" />
              {formatMinutes(issue.timeSpentMinutes)}
              {(issue.originalEstimateMinutes ?? 0) > 0 && ` / ${formatMinutes(issue.originalEstimateMinutes)}`}
            </span>
          )}
        </div>

        {assignee && (
          <div className="flex items-center gap-1.5 ml-auto shrink-0">
            <Avatar className="h-5 w-5">
              <AvatarImage src={assignee.avatar} />
              <AvatarFallback className="text-[9px]">
                {assignee.name?.[0]}
              </AvatarFallback>
            </Avatar>
            <span className="text-[10px] text-[#626F86] truncate max-w-[80px]">
              {assignee.name}
            </span>
          </div>
        )}
      </div>
    </div>
  );
};

export default KanbanCard;

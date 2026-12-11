
"use client";

import React, { useEffect, useState } from "react";
import { useSortable } from "@dnd-kit/sortable";
import { CSS } from "@dnd-kit/utilities";
import { Badge } from "./ui/badge";
import { Avatar, AvatarFallback, AvatarImage } from "./ui/avatar";
import axiosInstance from "@/lib/Axiosinstance";
import {
  AlertTriangle,
  Clock,
  GitBranch,
  CalendarDays,
} from "lucide-react";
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
  if (dueDate === today) return "Due Today";
  if (dueDate <= soon) return "Due Soon";

  return "On Track";
};

const dueDateStatusColors: Record<string, string> = {
  "On Track": "bg-green-50 text-green-700 border-green-200",
  "Due Today": "bg-orange-50 text-orange-700 border-orange-200",
  "Due Soon": "bg-yellow-50 text-yellow-700 border-yellow-200",
  Overdue: "bg-red-50 text-red-700 border-red-200",
  Completed: "bg-blue-50 text-blue-700 border-blue-200",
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
    if (!issue?.assigneeId || isOverlay) {
      setAssignee(null);
      return;
    }

    let cancelled = false;

    const fetchAssignee = async () => {
      try {
        const res = await axiosInstance.get(
          `/api/users/${issue.assigneeId}`
        );

        if (!cancelled) {
          setAssignee(res.data);
        }
      } catch (err) {
        if (!cancelled) {
          console.error("Failed to load assignee", err);
        }
      }
    };

    fetchAssignee();

    return () => {
      cancelled = true;
    };
  }, [issue?.assigneeId, isOverlay]);

  return (
    <div
      ref={sortable?.setNodeRef}
      style={style}
      {...sortable?.attributes}
      {...sortable?.listeners}
      onClick={(e) => {
        e.stopPropagation();
        onClick?.();
      }}
      className={`w-full min-w-0 rounded border bg-white p-3 shadow-sm transition-colors ${
        isOverlay
          ? "border-[#0052CC] shadow-lg"
          : "cursor-pointer hover:bg-[#F4F5F7] active:cursor-grabbing"
      } ${isBlocked ? "border-amber-300 bg-amber-50/20" : ""}`}
    >
      {/* Title */}
      <p className="mb-3 break-words text-sm font-medium leading-snug text-[#172B4D]">
        {issue.title}
      </p>

      {/* Meta */}
      <div className="mb-2 flex min-w-0 flex-wrap items-center justify-between gap-2">
        <div className="flex min-w-0 flex-wrap items-center gap-2">
          <div
            className={`h-4 w-4 shrink-0 rounded ${
              issueTypeColors[issue.type] || "bg-blue-500"
            }`}
          />

          <span className="break-all text-[11px] font-bold text-[#5E6C84]">
            {issue.key}
          </span>

          {issue.type === "SUBTASK" && (
            <span className="flex items-center gap-0.5 rounded border border-teal-200 bg-teal-50 px-1 text-[9px] font-semibold text-teal-700">
              <GitBranch className="h-2.5 w-2.5" />
              Subtask
            </span>
          )}
        </div>

        <Badge
          className={`shrink-0 text-xs ${
            priorityColors[issue.priority] || "bg-gray-100 text-gray-700"
          }`}
        >
          {issue.priority}
        </Badge>
      </div>

      {/* Due Date */}
      {issue.dueDate && (
        <div className="mb-2 flex min-w-0 flex-wrap items-center justify-between gap-2">
          <span className="flex items-center gap-1 text-[10px] text-[#5E6C84]">
            <CalendarDays className="h-3 w-3 shrink-0" />
            {(() => {
              const [year, month, day] = issue.dueDate.split("-").map(Number);

              return new Date(
                year,
                month - 1,
                day
              ).toLocaleDateString();
            })()}
          </span>

          {(() => {
            const dueStatus = getDueDateStatus(
              issue.dueDate,
              issue.status
            );

            return dueStatus ? (
              <span
                className={`rounded border px-1.5 py-0.5 text-[10px] font-semibold ${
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
      <div className="mt-2 flex min-w-0 flex-wrap items-center justify-between gap-2 border-t border-gray-100 pt-2">
        <div className="flex min-w-0 flex-wrap items-center gap-1.5">
          {isBlocked && (
            <span className="flex items-center gap-1 rounded border border-amber-300 bg-amber-100 px-1.5 py-0.5 text-[10px] font-semibold text-amber-700">
              <AlertTriangle className="h-3 w-3 shrink-0 text-amber-600" />
              Blocked
            </span>
          )}

          {((issue.timeSpentMinutes ?? 0) > 0 ||
            (issue.originalEstimateMinutes ?? 0) > 0) && (
            <span
              className="flex items-center gap-1 rounded border border-[#DFE1E6] bg-[#F4F5F7] px-1.5 py-0.5 text-[10px] text-[#5E6C84]"
              title={`Logged: ${formatMinutes(
                issue.timeSpentMinutes
              )} / Estimate: ${formatMinutes(
                issue.originalEstimateMinutes
              )}`}
            >
              <Clock className="h-2.5 w-2.5 shrink-0 text-[#0052CC]" />

              {formatMinutes(issue.timeSpentMinutes)}

              {(issue.originalEstimateMinutes ?? 0) > 0 &&
                ` / ${formatMinutes(issue.originalEstimateMinutes)}`}
            </span>
          )}
        </div>

        {assignee && (
          <div className="ml-auto flex min-w-0 shrink-0 items-center gap-1.5">
            <Avatar className="h-5 w-5 shrink-0">
              <AvatarImage src={assignee.avatar} />

              <AvatarFallback className="text-[9px]">
                {assignee.name?.[0]}
              </AvatarFallback>
            </Avatar>

            <span className="max-w-[80px] truncate text-[10px] text-[#626F86]">
              {assignee.name}
            </span>
          </div>
        )}
      </div>
    </div>
  );
};

export default KanbanCard;

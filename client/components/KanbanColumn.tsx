
"use client";

import { useDroppable } from "@dnd-kit/core";
import {
  SortableContext,
  verticalListSortingStrategy,
} from "@dnd-kit/sortable";
import React from "react";
import KanbanCard from "./KanbanCard";

const KanbanColumn = ({ column, issues, onIssueClick }: any) => {
  const { setNodeRef, isOver } = useDroppable({
    id: column.id,
  });

  return (
    <div
      className={`flex h-full max-h-full w-full flex-col rounded-lg border p-2 sm:p-3 ${
        isOver
          ? "border-blue-300 bg-blue-50"
          : "border-transparent bg-[#F4F5F7]"
      }`}
    >
      {/* Column Header */}
      <h3 className="mb-3 flex shrink-0 items-center justify-between gap-2 px-1 text-xs font-semibold uppercase tracking-wide text-[#5E6C84] sm:px-2">
        <span className="truncate">{column.title}</span>

        <span className="shrink-0 rounded-full bg-white px-2 py-0.5 text-xs font-medium text-[#42526E]">
          {issues.length}
        </span>
      </h3>

      {/* Droppable Issue List */}
      <div
        ref={setNodeRef}
        className="min-h-[100px] flex-1 space-y-2 overflow-y-auto overscroll-y-contain"
      >
        <SortableContext
          items={issues.map((i: any) => i.id)}
          strategy={verticalListSortingStrategy}
        >
          {issues.map((issue: any) => (
            <KanbanCard
              key={issue.id}
              issue={issue}
              isBlocked={issue.isBlocked}
              onClick={() => onIssueClick(issue)}
            />
          ))}
        </SortableContext>
      </div>

      {/* Empty Column Message */}
      {issues.length === 0 && (
        <div className="pointer-events-none py-4 text-center text-xs text-[#8993A4]">
          No issues
        </div>
      )}
    </div>
  );
};

export default KanbanColumn;

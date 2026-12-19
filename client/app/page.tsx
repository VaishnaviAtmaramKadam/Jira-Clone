
"use client";

import KanbanBoard from "@/components/KanbanBoard";
import { AvatarImage } from "@/components/ui/avatar";
import { Button } from "@/components/ui/button";
import { Avatar, AvatarFallback } from "@radix-ui/react-avatar";
import {
  CheckCircle2,
  ChevronRight,
  Copy,
  MoreHorizontal,
  RefreshCw,
  Share2,
  Users,
} from "lucide-react";
import { Suspense, useEffect, useRef, useState } from "react";
import { useAuth } from "@/lib/AuthContext";
import { useRouter } from "next/navigation";

export default function Home() {
  const { selectedProject } = useAuth();
  const router = useRouter();

  const [copied, setCopied] = useState(false);
  const [showMenu, setShowMenu] = useState(false);

  // Kanban filter states
  const [onlyMyIssues, setOnlyMyIssues] = useState(false);
  const [recentlyUpdated, setRecentlyUpdated] = useState(false);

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

  const handleShareBoard = async () => {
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
      console.error("Failed to copy board url", err);
    }
  };

  return (
    <div className="flex h-dvh min-h-0 min-w-0 flex-col overflow-x-hidden overflow-y-auto p-3 pb-6 overscroll-y-contain sm:p-4 sm:pb-8 md:min-h-screen md:h-auto md:overflow-x-hidden md:overflow-y-auto md:p-6">
      {/* Page Header */}
      <div className="mb-4 flex shrink-0 flex-col gap-3 sm:mb-6 sm:gap-4">

        {/* Breadcrumb */}
        <div className="flex min-w-0 items-center gap-2 overflow-x-auto whitespace-nowrap text-xs text-[#5E6C84] sm:text-sm">
          <span>Projects</span>
          <ChevronRight className="h-3.5 w-3.5 shrink-0" />
          <span className="max-w-[130px] truncate sm:max-w-none">
            {selectedProject?.name || "Platform Services"}
          </span>
          <ChevronRight className="h-3.5 w-3.5 shrink-0" />
          <span>Kanban Board</span>
        </div>

        {/* Title and Actions */}
        <div className="flex min-w-0 flex-row items-center justify-between gap-2 sm:gap-3">
          <h1 className="min-w-0 truncate text-xl font-semibold text-[#172B4D] sm:text-2xl">
            Kanban Board
          </h1>

          <div className="ml-auto flex shrink-0 items-center justify-end gap-2">
            <Button
              variant="outline"
              size="sm"
              onClick={handleShareBoard}
              className="flex h-8 items-center gap-1.5 border-[#DFE1E6] px-2.5 text-xs text-[#42526E] hover:bg-gray-100"
              title="Share board URL"
            >
              {copied ? (
                <>
                  <CheckCircle2 className="h-3.5 w-3.5 text-green-600" />
                  <span className="font-medium text-green-700">
                    Copied!
                  </span>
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
                className="h-8 w-8 border-[#DFE1E6] text-[#42526E] hover:bg-gray-100"
                title="Board options"
              >
                <MoreHorizontal className="h-4 w-4" />
              </Button>

              {showMenu && (
                <div className="absolute right-0 z-[100] mt-1 w-48 max-w-[calc(100vw-1.5rem)] rounded-md border border-[#DFE1E6] bg-white py-1 shadow-lg ring-1 ring-black ring-opacity-5">
                  <button
                    onClick={() => {
                      setShowMenu(false);
                      handleShareBoard();
                    }}
                    className="flex w-full items-center px-4 py-2 text-xs text-[#172B4D] hover:bg-gray-100"
                  >
                    <Copy className="mr-2 h-3.5 w-3.5 text-[#5E6C84]" />
                    <span>Copy Board Link</span>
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

                  <button
                    onClick={() => {
                      setShowMenu(false);
                      window.location.reload();
                    }}
                    className="flex w-full items-center px-4 py-2 text-xs text-[#172B4D] hover:bg-gray-100"
                  >
                    <RefreshCw className="mr-2 h-3.5 w-3.5 text-[#5E6C84]" />
                    <span>Reload Board</span>
                  </button>
                </div>
              )}
            </div>
          </div>
        </div>

        {/* Board Filters */}
        <div className="flex min-w-0 flex-wrap items-center gap-3 sm:gap-4">
          <div className="flex shrink-0 -space-x-2">
            {[1, 2, 3, 4].map((i) => (
              <Avatar
                key={i}
                className="h-8 w-8 rounded-full border-2 border-white"
              >
                <AvatarImage src={`https://i.pravatar.cc/150?u=${i}`} />
                <AvatarFallback>U{i}</AvatarFallback>
              </Avatar>
            ))}
          </div>

          <Button
            variant="outline"
            size="sm"
            onClick={() => setOnlyMyIssues((prev) => !prev)}
            aria-label="Show only assigned issues"
            title="Only show issues assigned to your account"
            aria-pressed={onlyMyIssues}
            className={`h-8 rounded-full border-dashed text-xs ${
              onlyMyIssues
                ? "border-[#0052CC] bg-[#DEEBFF] text-[#0052CC]"
                : "bg-transparent"
            }`}
          >
            Assigned to Me
          </Button>

          <Button
            variant="outline"
            size="sm"
            onClick={() => setRecentlyUpdated((prev) => !prev)}
            aria-label="Sort by latest update"
            title="Show recently updated issues first"
            aria-pressed={recentlyUpdated}
            className={`h-8 rounded-full border-dashed text-xs ${
              recentlyUpdated
                ? "border-[#0052CC] bg-[#DEEBFF] text-[#0052CC]"
                : "bg-transparent"
            }`}
          >
            Recent Updates First
          </Button>
          <span className="text-xs text-[#6B778C]">Quick board filters</span>
        </div>
      </div>

      {/* Kanban Board */}
      <div className="min-h-0 min-w-0 flex-1 overflow-auto overscroll-contain [touch-action:pan-x_pan-y] md:min-h-[60vh] md:overflow-x-auto md:overflow-y-visible md:overscroll-x-contain">
        <Suspense fallback={<div className="p-4 text-sm">Loading board...</div>}>
          <KanbanBoard
            onlyMyIssues={onlyMyIssues}
            recentlyUpdated={recentlyUpdated}
          />
        </Suspense>
      </div>
    </div>
  );
}

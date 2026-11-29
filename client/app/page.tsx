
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
    <div className="flex h-full flex-col p-6 overflow-hidden">
      <div className="mb-6 flex flex-col gap-4">
        <div className="flex items-center gap-2 text-sm text-[#5E6C84]">
          <span>Projects</span>
          <ChevronRight className="h-4 w-4" />
          <span>{selectedProject?.name || "Platform Services"}</span>
          <ChevronRight className="h-4 w-4" />
          <span>Kanban Board</span>
        </div>

        <div className="flex items-center justify-between">
          <h1 className="text-2xl font-semibold text-[#172B4D]">
            Kanban Board
          </h1>

          <div className="flex items-center gap-2">
            <Button
              variant="outline"
              size="sm"
              onClick={handleShareBoard}
              className="h-8 px-2.5 text-xs text-[#42526E] border-[#DFE1E6] hover:bg-gray-100 flex items-center gap-1.5"
              title="Share board URL"
            >
              {copied ? (
                <>
                  <CheckCircle2 className="h-3.5 w-3.5 text-green-600" />
                  <span className="text-green-700 font-medium">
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
                className="h-8 w-8 text-[#42526E] border-[#DFE1E6] hover:bg-gray-100"
                title="Board options"
              >
                <MoreHorizontal className="h-4 w-4" />
              </Button>

              {showMenu && (
                <div className="absolute right-0 mt-1 w-48 rounded-md bg-white py-1 shadow-lg ring-1 ring-black ring-opacity-5 z-50 border border-[#DFE1E6]">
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
        <div className="flex items-center gap-4 flex-wrap">
          <div className="flex -space-x-2">
            {[1, 2, 3, 4].map((i) => (
              <Avatar
                key={i}
                className="h-8 w-8 border-2 border-white rounded-full"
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
            aria-pressed={onlyMyIssues}
            className={`h-8 rounded-full border-dashed ${
              onlyMyIssues
                ? "bg-[#DEEBFF] border-[#0052CC] text-[#0052CC]"
                : "bg-transparent"
            }`}
          >
            Only My Issues
          </Button>

          <Button
            variant="outline"
            size="sm"
            onClick={() => setRecentlyUpdated((prev) => !prev)}
            aria-pressed={recentlyUpdated}
            className={`h-8 rounded-full border-dashed ${
              recentlyUpdated
                ? "bg-[#DEEBFF] border-[#0052CC] text-[#0052CC]"
                : "bg-transparent"
            }`}
          >
            Recently Updated
          </Button>
        </div>
      </div>

      <div className="flex-1 overflow-x-auto min-h-0">
        <Suspense fallback={<div>Loading board...</div>}>
          <KanbanBoard
            onlyMyIssues={onlyMyIssues}
            recentlyUpdated={recentlyUpdated}
          />
        </Suspense>
      </div>
    </div>
  );
}

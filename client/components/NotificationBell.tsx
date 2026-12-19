"use client";

import React, { useState, useRef, useEffect } from "react";
import { createPortal } from "react-dom";
import { useRouter } from "next/navigation";
import {
  Bell,
  Check,
  CheckCheck,
  Trash2,
  UserCheck,
  MessageSquare,
  ArrowRightCircle,
  AtSign,
  Info,
  ExternalLink,
} from "lucide-react";
import { useNotifications, AppNotification } from "@/lib/useNotifications";
import { formatRelativeTime } from "@/lib/timeUtils";

interface NotificationBellProps {
  className?: string;
}

export const NotificationBell: React.FC<NotificationBellProps> = ({ className }) => {
  const router = useRouter();
  const {
    notifications,
    unreadCount,
    loading,
    markAsRead,
    markAllAsRead,
    deleteNotification,
  } = useNotifications();

  const [isOpen, setIsOpen] = useState(false);
  const [filter, setFilter] = useState<"all" | "unread">("all");
  const dropdownRef = useRef<HTMLDivElement>(null);
  const bellButtonRef = useRef<HTMLButtonElement>(null);
  const dropdownPanelRef = useRef<HTMLDivElement>(null);
  const [panelPosition, setPanelPosition] = useState({ top: 64, left: 16, width: 350 });

  useEffect(() => {
    const handleClickOutside = (e: MouseEvent) => {
      if (
        dropdownRef.current && !dropdownRef.current.contains(e.target as Node) &&
        dropdownPanelRef.current && !dropdownPanelRef.current.contains(e.target as Node)
      ) {
        setIsOpen(false);
      }
    };
    if (isOpen) document.addEventListener("mousedown", handleClickOutside);
    return () => document.removeEventListener("mousedown", handleClickOutside);
  }, [isOpen]);

  const filteredNotifications = notifications.filter((n) =>
    filter === "unread" ? !n.isRead : true
  );

  const handleNotificationClick = (notif: AppNotification) => {
    if (!notif.isRead) markAsRead(notif.id);
    setIsOpen(false);
    if (notif.relatedIssueId) router.push(`/?selectedIssue=${notif.relatedIssueId}`);
  };

  const getNotificationIcon = (type: string) => {
    switch (type) {
      case "ISSUE_ASSIGNED":
        return <UserCheck className="h-4 w-4 text-indigo-600" />;
      case "ISSUE_STATUS_CHANGED":
        return <ArrowRightCircle className="h-4 w-4 text-blue-600" />;
      case "ISSUE_COMMENTED":
        return <MessageSquare className="h-4 w-4 text-emerald-600" />;
      case "USER_MENTIONED":
        return <AtSign className="h-4 w-4 text-purple-600" />;
      default:
        return <Info className="h-4 w-4 text-amber-600" />;
    }
  };

  return (
    <div className={`relative ${className || ""}`} ref={dropdownRef}>
      <button
        type="button"
        ref={bellButtonRef}
        onClick={() => {
          if (!isOpen && bellButtonRef.current) {
            const rect = bellButtonRef.current.getBoundingClientRect();
            const margin = 12;
            const width = Math.min(350, window.innerWidth - margin * 2);
            const left = Math.min(Math.max(margin, rect.left), window.innerWidth - width - margin);
            const top = Math.min(rect.bottom + 8, window.innerHeight - 220);
            setPanelPosition({ top, left, width });
          }
          setIsOpen((prev) => !prev);
        }}
        className="relative flex h-9 w-9 shrink-0 items-center justify-center rounded-full border border-[#DFE1E6] bg-white text-[#0052CC] shadow-sm transition-colors hover:border-[#B3D4FF] hover:bg-[#DEEBFF] hover:text-[#0747A6]"
        aria-label="Notifications"
        title="Notifications"
        aria-expanded={isOpen}
      >
        <Bell className="h-5 w-5" />
        {unreadCount > 0 && (
          <span className="absolute top-1 right-0 z-10 flex h-[14px] min-w-[14px] items-center justify-center rounded-full bg-red-600 px-0.5 text-[8px] font-semibold leading-none text-white shadow ring-1 ring-[#F4F5F7]">
            {unreadCount > 99 ? "99+" : unreadCount}
          </span>
        )}
      </button>

      {isOpen && createPortal((
        <div ref={dropdownPanelRef} style={{ position: "fixed", top: panelPosition.top, left: panelPosition.left, width: panelPosition.width, maxWidth: "calc(100vw - 24px)", maxHeight: `calc(100dvh - ${panelPosition.top + 12}px)`, boxSizing: "border-box" }} className="z-[100] flex flex-col overflow-hidden rounded-lg border border-[#DFE1E6] bg-white shadow-xl">
          <div className="flex shrink-0 items-center justify-between gap-3 border-b border-[#DFE1E6] px-4 py-3">
            <div className="flex min-w-0 items-center gap-2">
              <h3 className="text-sm font-semibold text-[#172B4D]">Notifications</h3>
              {unreadCount > 0 && (
                <span className="shrink-0 rounded-full bg-blue-100 px-2 py-0.5 text-xs font-semibold text-[#0052CC]">
                  {unreadCount} new
                </span>
              )}
            </div>
            {unreadCount > 0 && (
              <button type="button" onClick={markAllAsRead} className="flex shrink-0 items-center gap-1 text-xs font-medium text-[#0052CC] hover:underline">
                <CheckCheck className="h-3.5 w-3.5" />
                Mark all read
              </button>
            )}
          </div>

          <div className="flex shrink-0 border-b border-[#DFE1E6] px-2 pt-1 text-xs font-medium">
            <button type="button" onClick={() => setFilter("all")} className={`border-b-2 px-3 py-1.5 transition-colors ${filter === "all" ? "border-[#0052CC] text-[#0052CC] font-semibold" : "border-transparent text-[#6B778C] hover:text-[#172B4D]"}`}>
              All ({notifications.length})
            </button>
            <button type="button" onClick={() => setFilter("unread")} className={`border-b-2 px-3 py-1.5 transition-colors ${filter === "unread" ? "border-[#0052CC] text-[#0052CC] font-semibold" : "border-transparent text-[#6B778C] hover:text-[#172B4D]"}`}>
              Unread ({unreadCount})
            </button>
          </div>

          <div className="min-h-0 flex-1 divide-y divide-[#F4F5F7] overflow-y-auto overscroll-contain [touch-action:pan-y]">
            {loading && notifications.length === 0 ? (
              <div className="py-8 text-center text-sm text-[#6B778C]">Loading notifications…</div>
            ) : filteredNotifications.length === 0 ? (
              <div className="py-8 text-center text-sm text-[#6B778C]">
                {filter === "unread" ? "No unread notifications" : "No notifications yet"}
              </div>
            ) : (
              filteredNotifications.map((notif) => (
                <div key={notif.id} className={`group relative flex items-start gap-3 p-3 transition-colors hover:bg-[#F4F5F7] ${!notif.isRead ? "bg-blue-50/50" : ""}`}>
                  <div className="relative mt-0.5 shrink-0">
                    {notif.senderAvatar ? (
                      <img src={notif.senderAvatar} alt={notif.senderName || "Sender"} className="h-8 w-8 rounded-full object-cover" />
                    ) : (
                      <div className="flex h-8 w-8 items-center justify-center rounded-full bg-slate-100">{getNotificationIcon(notif.type)}</div>
                    )}
                    {!notif.isRead && <span className="absolute -right-0.5 -top-0.5 h-2 w-2 rounded-full bg-[#0052CC]" />}
                  </div>
                  <div className="min-w-0 flex-1 cursor-pointer" onClick={() => handleNotificationClick(notif)}>
                    {notif.senderName && <p className="mb-0.5 text-xs font-semibold text-[#172B4D]">{notif.senderName}</p>}
                    <p className={`whitespace-normal break-words text-sm leading-5 ${!notif.isRead ? "font-semibold text-[#172B4D]" : "text-[#42526E]"}`}>{notif.message}</p>
                    <p className="mt-1 text-xs text-[#6B778C]">{formatRelativeTime(notif.createdAt)}</p>
                  </div>
                  <div className="flex shrink-0 items-center gap-1 opacity-80 group-hover:opacity-100">
                    {!notif.isRead && (
                      <button type="button" onClick={(e) => { e.stopPropagation(); markAsRead(notif.id); }} title="Mark as read" aria-label="Mark notification as read" className="rounded p-1 text-[#6B778C] hover:bg-white hover:text-[#0052CC]">
                        <Check className="h-3.5 w-3.5" />
                      </button>
                    )}
                    <button type="button" onClick={(e) => { e.stopPropagation(); deleteNotification(notif.id); }} title="Delete notification" aria-label="Delete notification" className="rounded p-1 text-[#6B778C] hover:bg-white hover:text-red-600">
                      <Trash2 className="h-3.5 w-3.5" />
                    </button>
                  </div>
                </div>
              ))
            )}
          </div>

          <div className="shrink-0 rounded-b-lg border-t border-[#DFE1E6] bg-[#FAFBFC] p-2 text-center">
            <button type="button" onClick={() => { setIsOpen(false); router.push("/notifications"); }} className="inline-flex items-center gap-1 text-xs font-medium text-[#0052CC] hover:underline">
              View all notifications
              <ExternalLink className="h-3 w-3" />
            </button>
          </div>
        </div>
      ), document.body)}
    </div>
  );
};

export default NotificationBell;

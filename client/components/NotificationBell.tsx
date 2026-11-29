"use client";

import React, { useState, useRef, useEffect } from "react";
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

  // Close dropdown on outside click
  useEffect(() => {
    const handleClickOutside = (e: MouseEvent) => {
      if (dropdownRef.current && !dropdownRef.current.contains(e.target as Node)) {
        setIsOpen(false);
      }
    };
    if (isOpen) {
      document.addEventListener("mousedown", handleClickOutside);
    }
    return () => {
      document.removeEventListener("mousedown", handleClickOutside);
    };
  }, [isOpen]);

  const filteredNotifications = notifications.filter((n) => {
    if (filter === "unread") return !n.isRead;
    return true;
  });

  const handleNotificationClick = (notif: AppNotification) => {
    if (!notif.isRead) {
      markAsRead(notif.id);
    }
    setIsOpen(false);
    if (notif.relatedIssueId) {
      router.push(`/?selectedIssue=${notif.relatedIssueId}`);
    }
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
      {/* Bell Button */}
      <button
        type="button"
        onClick={() => setIsOpen((prev) => !prev)}
        className="relative flex h-8 w-8 items-center justify-center rounded-md text-[#42526E] hover:bg-[#EBECF0] hover:text-[#172B4D] transition-colors"
        aria-label="Notifications"
        title="Notifications"
      >
        <Bell className="h-5 w-5" />
        {unreadCount > 0 && (
          <span className="absolute -top-1 -right-1 flex h-4 min-w-[16px] items-center justify-center rounded-full bg-red-600 px-1 text-[10px] font-bold text-white shadow">
            {unreadCount > 99 ? "99+" : unreadCount}
          </span>
        )}
      </button>

      {/* Dropdown Menu */}
      {isOpen && (
        <div className="absolute right-0 top-10 z-50 w-80 sm:w-96 rounded-lg border border-[#DFE1E6] bg-white shadow-xl">
          {/* Header */}
          <div className="flex items-center justify-between border-b border-[#DFE1E6] px-4 py-3">
            <div className="flex items-center gap-2">
              <h3 className="font-semibold text-sm text-[#172B4D]">Notifications</h3>
              {unreadCount > 0 && (
                <span className="rounded-full bg-blue-100 px-2 py-0.5 text-xs font-semibold text-[#0052CC]">
                  {unreadCount} new
                </span>
              )}
            </div>
            {unreadCount > 0 && (
              <button
                type="button"
                onClick={markAllAsRead}
                className="flex items-center gap-1 text-xs font-medium text-[#0052CC] hover:underline"
              >
                <CheckCheck className="h-3.5 w-3.5" />
                Mark all read
              </button>
            )}
          </div>

          {/* Filter Tabs */}
          <div className="flex border-b border-[#DFE1E6] px-2 pt-1 text-xs font-medium">
            <button
              type="button"
              onClick={() => setFilter("all")}
              className={`px-3 py-1.5 border-b-2 transition-colors ${
                filter === "all"
                  ? "border-[#0052CC] text-[#0052CC] font-semibold"
                  : "border-transparent text-[#6B778C] hover:text-[#172B4D]"
              }`}
            >
              All ({notifications.length})
            </button>
            <button
              type="button"
              onClick={() => setFilter("unread")}
              className={`px-3 py-1.5 border-b-2 transition-colors ${
                filter === "unread"
                  ? "border-[#0052CC] text-[#0052CC] font-semibold"
                  : "border-transparent text-[#6B778C] hover:text-[#172B4D]"
              }`}
            >
              Unread ({unreadCount})
            </button>
          </div>

          {/* Notification List */}
          <div className="max-h-80 overflow-y-auto divide-y divide-[#F4F5F7]">
            {loading && notifications.length === 0 ? (
              <div className="py-8 text-center text-xs text-[#6B778C]">
                Loading notifications…
              </div>
            ) : filteredNotifications.length === 0 ? (
              <div className="py-8 text-center text-xs text-[#6B778C]">
                {filter === "unread" ? "No unread notifications" : "No notifications yet"}
              </div>
            ) : (
              filteredNotifications.map((notif) => (
                <div
                  key={notif.id}
                  className={`group relative flex items-start gap-3 p-3 transition-colors hover:bg-[#F4F5F7] ${
                    !notif.isRead ? "bg-blue-50/50" : ""
                  }`}
                >
                  {/* Unread indicator / Icon */}
                  <div className="relative mt-0.5 flex-shrink-0">
                    <div className="flex h-7 w-7 items-center justify-center rounded-full bg-slate-100">
                      {getNotificationIcon(notif.type)}
                    </div>
                    {!notif.isRead && (
                      <span className="absolute -top-0.5 -right-0.5 h-2 w-2 rounded-full bg-[#0052CC]" />
                    )}
                  </div>

                  {/* Message & Meta */}
                  <div
                    className="flex-1 min-w-0 cursor-pointer"
                    onClick={() => handleNotificationClick(notif)}
                  >
                    <p className={`text-xs ${!notif.isRead ? "font-semibold text-[#172B4D]" : "text-[#42526E]"}`}>
                      {notif.message}
                    </p>
                    <p className="mt-1 text-[11px] text-[#6B778C]">
                      {formatRelativeTime(notif.createdAt)}
                    </p>
                  </div>

                  {/* Actions */}
                  <div className="flex items-center gap-1 opacity-80 group-hover:opacity-100">
                    {!notif.isRead && (
                      <button
                        type="button"
                        onClick={(e) => {
                          e.stopPropagation();
                          markAsRead(notif.id);
                        }}
                        title="Mark as read"
                        className="rounded p-1 text-[#6B778C] hover:bg-white hover:text-[#0052CC]"
                      >
                        <Check className="h-3.5 w-3.5" />
                      </button>
                    )}
                    <button
                      type="button"
                      onClick={(e) => {
                        e.stopPropagation();
                        deleteNotification(notif.id);
                      }}
                      title="Delete notification"
                      className="rounded p-1 text-[#6B778C] hover:bg-white hover:text-red-600"
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                    </button>
                  </div>
                </div>
              ))
            )}
          </div>

          {/* Footer */}
          <div className="border-t border-[#DFE1E6] p-2 bg-[#FAFBFC] rounded-b-lg text-center">
            <button
              type="button"
              onClick={() => {
                setIsOpen(false);
                router.push("/notifications");
              }}
              className="inline-flex items-center gap-1 text-xs font-medium text-[#0052CC] hover:underline"
            >
              View all notifications
              <ExternalLink className="h-3 w-3" />
            </button>
          </div>
        </div>
      )}
    </div>
  );
};

export default NotificationBell;

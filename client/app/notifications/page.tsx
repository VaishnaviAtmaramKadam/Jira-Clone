"use client";

import React, { useState } from "react";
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
  ChevronRight,
  Search,
  ExternalLink,
  Unlock,
} from "lucide-react";
import { useNotifications, AppNotification } from "@/lib/useNotifications";
import { formatRelativeTime } from "@/lib/timeUtils";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";

export default function NotificationsPage() {
  const router = useRouter();
  const {
    notifications,
    unreadCount,
    loading,
    markAsRead,
    markAllAsRead,
    deleteNotification,
  } = useNotifications();

  const [activeTab, setActiveTab] = useState<"all" | "unread">("all");
  const [searchTerm, setSearchTerm] = useState("");

  const filteredNotifications = notifications.filter((notif) => {
    if (activeTab === "unread" && notif.isRead) return false;
    if (
      searchTerm &&
      !notif.message.toLowerCase().includes(searchTerm.toLowerCase())
    ) {
      return false;
    }
    return true;
  });

  const getNotificationIcon = (type: string) => {
    switch (type) {
      case "ISSUE_ASSIGNED":
        return <UserCheck className="h-5 w-5 text-indigo-600" />;
      case "ISSUE_STATUS_CHANGED":
        return <ArrowRightCircle className="h-5 w-5 text-blue-600" />;
      case "ISSUE_COMMENTED":
        return <MessageSquare className="h-5 w-5 text-emerald-600" />;
      case "USER_MENTIONED":
        return <AtSign className="h-5 w-5 text-purple-600" />;
      case "TASK_UNBLOCKED":
        return <Unlock className="h-5 w-5 text-emerald-600" />;
      default:
        return <Info className="h-5 w-5 text-amber-600" />;
    }
  };

  const handleNotificationClick = (notif: AppNotification) => {
    if (!notif.isRead) {
      markAsRead(notif.id);
    }
    if (notif.relatedIssueId) {
      router.push(`/?selectedIssue=${notif.relatedIssueId}`);
    }
  };

  return (
    <div className="flex h-full flex-col p-6 overflow-y-auto">
      {/* Breadcrumb */}
      <div className="mb-6 flex flex-col gap-4">
        <div className="flex items-center gap-2 text-sm text-[#5E6C84]">
          <span>Home</span>
          <ChevronRight className="h-4 w-4" />
          <span>Notifications</span>
        </div>

        {/* Page Header */}
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-3">
            <div className="flex h-10 w-10 items-center justify-center rounded-lg bg-[#0052CC] text-white">
              <Bell className="h-5 w-5" />
            </div>
            <div>
              <h1 className="text-2xl font-semibold text-[#172B4D]">
                Notifications
              </h1>
              <p className="text-xs text-[#6B778C]">
                Stay updated on issue assignments, status updates, comments, and mentions.
              </p>
            </div>
          </div>

          {unreadCount > 0 && (
            <Button
              variant="outline"
              size="sm"
              onClick={markAllAsRead}
              className="flex items-center gap-2 text-xs border-[#DFE1E6] hover:bg-[#F4F5F7] text-[#0052CC]"
            >
              <CheckCheck className="h-4 w-4" />
              Mark all as read ({unreadCount})
            </Button>
          )}
        </div>
      </div>

      {/* Toolbar: Tabs & Search */}
      <div className="mb-4 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between border-b pb-3">
        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={() => setActiveTab("all")}
            className={`rounded-md px-3 py-1.5 text-xs font-semibold transition-colors ${
              activeTab === "all"
                ? "bg-[#0052CC] text-white"
                : "bg-transparent text-[#42526E] hover:bg-[#EBECF0]"
            }`}
          >
            All ({notifications.length})
          </button>
          <button
            type="button"
            onClick={() => setActiveTab("unread")}
            className={`rounded-md px-3 py-1.5 text-xs font-semibold transition-colors ${
              activeTab === "unread"
                ? "bg-[#0052CC] text-white"
                : "bg-transparent text-[#42526E] hover:bg-[#EBECF0]"
            }`}
          >
            Unread ({unreadCount})
          </button>
        </div>

        <div className="relative w-full sm:w-64">
          <Search className="absolute left-2.5 top-2.5 h-4 w-4 text-[#6B778C]" />
          <Input
            placeholder="Filter notifications…"
            value={searchTerm}
            onChange={(e) => setSearchTerm(e.target.value)}
            className="pl-8 h-9 text-xs border-[#DFE1E6] focus-visible:ring-[#0052CC]"
          />
        </div>
      </div>

      {/* Notification List */}
      <div className="space-y-2">
        {loading && notifications.length === 0 ? (
          <div className="rounded-lg border border-[#DFE1E6] bg-white p-12 text-center text-sm text-[#6B778C]">
            Loading notifications…
          </div>
        ) : filteredNotifications.length === 0 ? (
          <div className="rounded-lg border border-[#DFE1E6] bg-white p-12 text-center">
            <Bell className="mx-auto mb-2 h-8 w-8 text-[#6B778C] opacity-40" />
            <p className="text-sm font-semibold text-[#172B4D]">No notifications found</p>
            <p className="mt-1 text-xs text-[#6B778C]">
              {activeTab === "unread"
                ? "You're all caught up! No unread notifications."
                : "Notifications regarding your assigned issues and mentions will appear here."}
            </p>
          </div>
        ) : (
          filteredNotifications.map((notif) => (
            <div
              key={notif.id}
              className={`flex items-start justify-between gap-4 rounded-lg border p-4 transition-colors hover:shadow-sm ${
                !notif.isRead
                  ? "border-blue-200 bg-blue-50/40 hover:bg-blue-50/60"
                  : "border-[#DFE1E6] bg-white hover:bg-[#F4F5F7]"
              }`}
            >
              <div
                className="flex flex-1 items-start gap-3 cursor-pointer"
                onClick={() => handleNotificationClick(notif)}
              >
                <div className="flex h-9 w-9 flex-shrink-0 items-center justify-center rounded-full bg-slate-100 shadow-sm">
                  {getNotificationIcon(notif.type)}
                </div>

                <div className="flex-1 min-w-0">
                  <div className="flex items-center gap-2">
                    <p className={`text-sm ${!notif.isRead ? "font-semibold text-[#172B4D]" : "text-[#42526E]"}`}>
                      {notif.message}
                    </p>
                    {!notif.isRead && (
                      <span className="h-2 w-2 rounded-full bg-[#0052CC]" title="Unread" />
                    )}
                  </div>

                  <div className="mt-1 flex items-center gap-3 text-xs text-[#6B778C]">
                    <span>{formatRelativeTime(notif.createdAt)}</span>
                    {notif.relatedIssueId && (
                      <span className="flex items-center gap-1 text-[#0052CC] hover:underline">
                        View issue <ExternalLink className="h-3 w-3" />
                      </span>
                    )}
                  </div>
                </div>
              </div>

              {/* Actions */}
              <div className="flex items-center gap-1">
                {!notif.isRead && (
                  <Button
                    variant="ghost"
                    size="sm"
                    onClick={() => markAsRead(notif.id)}
                    className="h-8 px-2 text-xs text-[#0052CC] hover:bg-blue-100/50"
                    title="Mark as read"
                  >
                    <Check className="h-4 w-4 mr-1" />
                    Mark read
                  </Button>
                )}
                <Button
                  variant="ghost"
                  size="sm"
                  onClick={() => deleteNotification(notif.id)}
                  className="h-8 px-2 text-xs text-[#6B778C] hover:text-red-600 hover:bg-red-50"
                  title="Delete"
                >
                  <Trash2 className="h-4 w-4" />
                </Button>
              </div>
            </div>
          ))
        )}
      </div>
    </div>
  );
}

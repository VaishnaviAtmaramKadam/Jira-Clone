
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
    <div className="flex h-full min-h-0 flex-col overflow-y-auto p-3 sm:p-5 lg:p-6">
      {/* Breadcrumb */}
      <div className="mb-4 flex items-center gap-2 text-xs text-[#5E6C84] sm:mb-6 sm:text-sm">
        <span>Home</span>
        <ChevronRight className="h-4 w-4 shrink-0" />
        <span>Notifications</span>
      </div>

      {/* Page Header */}
      <div className="mb-5 flex flex-col gap-4 sm:mb-6 lg:flex-row lg:items-center lg:justify-between">
        <div className="flex min-w-0 items-start gap-3">
          <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-lg bg-[#0052CC] text-white sm:h-12 sm:w-12">
            <Bell className="h-5 w-5 sm:h-6 sm:w-6" />
          </div>

          <div className="min-w-0">
            <h1 className="text-xl font-semibold text-[#172B4D] sm:text-2xl">
              Notifications
            </h1>
            <p className="mt-1 max-w-2xl text-xs leading-relaxed text-[#6B778C] sm:text-sm">
              Stay updated on issue assignments, status updates, comments, and
              mentions.
            </p>
          </div>
        </div>

        {unreadCount > 0 && (
          <Button
            variant="outline"
            size="sm"
            onClick={markAllAsRead}
            className="w-full shrink-0 gap-2 border-[#DFE1E6] text-xs text-[#0052CC] hover:bg-[#F4F5F7] sm:w-auto"
          >
            <CheckCheck className="h-4 w-4" />
            Mark all as read ({unreadCount})
          </Button>
        )}
      </div>

      {/* Toolbar */}
      <div className="mb-4 flex flex-col gap-3 border-b border-[#DFE1E6] pb-3 sm:flex-row sm:items-center sm:justify-between">
        <div className="flex w-full items-center gap-2 sm:w-auto">
          <button
            type="button"
            onClick={() => setActiveTab("all")}
            className={`flex-1 rounded-md px-3 py-2 text-xs font-semibold transition-colors sm:flex-none ${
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
            className={`flex-1 rounded-md px-3 py-2 text-xs font-semibold transition-colors sm:flex-none ${
              activeTab === "unread"
                ? "bg-[#0052CC] text-white"
                : "bg-transparent text-[#42526E] hover:bg-[#EBECF0]"
            }`}
          >
            Unread ({unreadCount})
          </button>
        </div>

        <div className="relative w-full sm:max-w-xs">
          <Search className="absolute left-2.5 top-2.5 h-4 w-4 text-[#6B778C]" />
          <Input
            placeholder="Filter notifications..."
            value={searchTerm}
            onChange={(e) => setSearchTerm(e.target.value)}
            className="h-9 w-full border-[#DFE1E6] pl-8 text-xs focus-visible:ring-[#0052CC]"
          />
        </div>
      </div>

      {/* Notification List */}
      <div className="space-y-2">
        {loading && notifications.length === 0 ? (
          <div className="rounded-lg border border-[#DFE1E6] bg-white p-8 text-center text-sm text-[#6B778C] sm:p-12">
            Loading notifications...
          </div>
        ) : filteredNotifications.length === 0 ? (
          <div className="rounded-lg border border-[#DFE1E6] bg-white p-8 text-center sm:p-12">
            <Bell className="mx-auto mb-2 h-8 w-8 text-[#6B778C] opacity-40" />
            <p className="text-sm font-semibold text-[#172B4D]">
              No notifications found
            </p>
            <p className="mt-1 text-xs leading-relaxed text-[#6B778C]">
              {activeTab === "unread"
                ? "You're all caught up! No unread notifications."
                : "Notifications regarding your assigned issues and mentions will appear here."}
            </p>
          </div>
        ) : (
          filteredNotifications.map((notif) => (
            <div
              key={notif.id}
              className={`flex min-w-0 flex-col gap-3 rounded-lg border p-3 transition-colors hover:shadow-sm sm:flex-row sm:items-start sm:justify-between sm:gap-4 sm:p-4 ${
                !notif.isRead
                  ? "border-blue-200 bg-blue-50/40 hover:bg-blue-50/60"
                  : "border-[#DFE1E6] bg-white hover:bg-[#F4F5F7]"
              }`}
            >
              {/* Notification Content */}
              <button
                type="button"
                onClick={() => handleNotificationClick(notif)}
                className="flex min-w-0 flex-1 cursor-pointer items-start gap-3 text-left"
              >
                {notif.senderAvatar ? (
                  <img src={notif.senderAvatar} alt={notif.senderName || "Sender"} className="h-9 w-9 shrink-0 rounded-full object-cover shadow-sm" />
                ) : (
                  <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-slate-100 shadow-sm">
                    {getNotificationIcon(notif.type)}
                  </div>
                )}

                <div className="min-w-0 flex-1">
                  {notif.senderName && <p className="mb-1 text-xs font-semibold text-[#172B4D]">{notif.senderName}</p>}
                  <div className="flex min-w-0 items-start gap-2">
                    <p
                      className={`min-w-0 flex-1 break-words text-sm leading-relaxed ${
                        !notif.isRead
                          ? "font-semibold text-[#172B4D]"
                          : "text-[#42526E]"
                      }`}
                    >
                      {notif.message}
                    </p>

                    {!notif.isRead && (
                      <span
                        className="mt-1 h-2 w-2 shrink-0 rounded-full bg-[#0052CC]"
                        title="Unread"
                        aria-label="Unread"
                      />
                    )}
                  </div>

                  <div className="mt-2 flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-[#6B778C]">
                    <span>{formatRelativeTime(notif.createdAt)}</span>

                    {notif.relatedIssueId && (
                      <span className="inline-flex items-center gap-1 text-[#0052CC]">
                        View issue
                        <ExternalLink className="h-3 w-3" />
                      </span>
                    )}
                  </div>
                </div>
              </button>

              {/* Actions */}
              <div className="flex shrink-0 items-center justify-end gap-1 border-t border-black/5 pt-2 sm:border-0 sm:pt-0">
                {!notif.isRead && (
                  <Button
                    variant="ghost"
                    size="sm"
                    onClick={() => markAsRead(notif.id)}
                    className="h-8 gap-1 px-2 text-xs text-[#0052CC] hover:bg-blue-100/50"
                    title="Mark as read"
                    aria-label="Mark as read"
                  >
                    <Check className="h-4 w-4" />
                    <span>Mark read</span>
                  </Button>
                )}

                <Button
                  variant="ghost"
                  size="sm"
                  onClick={() => deleteNotification(notif.id)}
                  className="h-8 w-8 p-0 text-[#6B778C] hover:bg-red-50 hover:text-red-600"
                  title="Delete notification"
                  aria-label="Delete notification"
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

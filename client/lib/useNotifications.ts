"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import axiosInstance from "./Axiosinstance";
import { useAuth } from "./AuthContext";
import { Client, IMessage, StompSubscription } from "@stomp/stompjs";
import SockJS from "sockjs-client";
import { getValidAuthToken } from "./authUtils";

export interface AppNotification {
  id: string;
  notificationId?: string;
  recipientUserId: string;
  actorUserId?: string;
  senderName?: string;
  senderAvatar?: string | null;
  type: string;
  message: string;
  relatedIssueId?: string;
  projectId?: string;
  isRead: boolean;
  createdAt: string;
}

export const useNotifications = () => {
  const { user } = useAuth();
  const [notifications, setNotifications] = useState<AppNotification[]>([]);
  const [unreadCount, setUnreadCount] = useState<number>(0);
  const [loading, setLoading] = useState<boolean>(false);
  const processedNotifIdsRef = useRef<Set<string>>(new Set());

  // Keep separate hook instances (sidebar and dropdown) synchronized immediately.
  useEffect(() => {
    const handleNotificationRead = (event: Event) => {
      const detail = (event as CustomEvent<{ id: string; wasUnread: boolean }>).detail;
      if (!detail?.id) return;
      setNotifications((prev) =>
        prev.map((n) => (n.id === detail.id ? { ...n, isRead: true } : n))
      );
      if (detail.wasUnread) {
        setUnreadCount((prev) => Math.max(0, prev - 1));
      }
    };

    const handleNotificationDeleted = (event: Event) => {
      const detail = (event as CustomEvent<{ id: string }>).detail;
      if (!detail?.id) return;
      setNotifications((prev) => prev.filter((n) => n.id !== detail.id));
    };

    window.addEventListener("jira-notification-read", handleNotificationRead);
    window.addEventListener("jira-notification-deleted", handleNotificationDeleted);
    return () => {
      window.removeEventListener("jira-notification-read", handleNotificationRead);
      window.removeEventListener("jira-notification-deleted", handleNotificationDeleted);
    };
  }, []);

  // 1. Fetch notifications
  const fetchNotifications = useCallback(async () => {
    if (!user?.id) return;
    try {
      setLoading(true);
      const res = await axiosInstance.get("/api/notifications");
      const list: AppNotification[] = res.data || [];
      setNotifications(list);
      // Track loaded IDs to prevent duplicates
      list.forEach((n) => {
        if (n.id) processedNotifIdsRef.current.add(n.id);
      });
    } catch (err) {
      console.error("[Notifications] Failed to load notifications", err);
    } finally {
      setLoading(false);
    }
  }, [user?.id]);

  // 2. Fetch unread count
  const fetchUnreadCount = useCallback(async () => {
    if (!user?.id) return;
    try {
      const res = await axiosInstance.get("/api/notifications/unread-count");
      if (typeof res.data?.count === "number") {
        setUnreadCount(res.data.count);
      }
    } catch (err) {
      console.error("[Notifications] Failed to load unread count", err);
    }
  }, [user?.id]);

  // 3. Mark individual notification as read
  const markAsRead = useCallback(async (id: string) => {
    if (!id) return;
    try {
      // Broadcast an optimistic update so every bell/sidebar hook instance updates immediately.
      const target = notifications.find((n) => n.id === id);
      window.dispatchEvent(
        new CustomEvent("jira-notification-read", {
          detail: { id, wasUnread: Boolean(target && !target.isRead) },
        })
      );

      await axiosInstance.put(`/api/notifications/${id}/read`);
    } catch (err) {
      console.error(`[Notifications] Failed to mark ${id} as read`, err);
      // Revert if error
      fetchUnreadCount();
      fetchNotifications();
    }
  }, [notifications, fetchUnreadCount, fetchNotifications]);

  // 4. Mark all as read
  const markAllAsRead = useCallback(async () => {
    try {
      // Optimistic update
      setNotifications((prev) => prev.map((n) => ({ ...n, isRead: true })));
      setUnreadCount(0);

      await axiosInstance.put("/api/notifications/read-all");
    } catch (err) {
      console.error("[Notifications] Failed to mark all as read", err);
      fetchUnreadCount();
      fetchNotifications();
    }
  }, [fetchUnreadCount, fetchNotifications]);

  // 5. Delete notification
  const deleteNotification = useCallback(
    async (id: string) => {
      if (!id) return;
      try {
        await axiosInstance.delete(`/api/notifications/${id}`);

        // Remove the deleted item from every mounted notification hook instance.
        window.dispatchEvent(
          new CustomEvent("jira-notification-deleted", { detail: { id } })
        );

        // Always trust the backend count instead of decrementing a possibly stale local value.
        await fetchUnreadCount();
      } catch (err) {
        console.error(`[Notifications] Failed to delete ${id}`, err);
        fetchNotifications();
        fetchUnreadCount();
      }
    },
    [fetchNotifications, fetchUnreadCount]
  );

  // Initial load
  useEffect(() => {
    if (user?.id) {
      fetchNotifications();
      fetchUnreadCount();
    } else {
      setNotifications([]);
      setUnreadCount(0);
      processedNotifIdsRef.current.clear();
    }
  }, [user?.id, fetchNotifications, fetchUnreadCount]);

  // Real-time WebSocket subscription for user notifications
  useEffect(() => {
    if (typeof window === "undefined") return;
    if (!user?.id) return;

    const token = getValidAuthToken(user?.id);
    if (!token) {
      console.warn("[Notifications] No valid JWT token found for user, skipping WS connection");
      return;
    }

    const baseUrl =
    process.env.NEXT_PUBLIC_BACKEND_URL ||
    "http://localhost:8080";
    const wsUrl = `${baseUrl.replace(/\/$/, "")}/ws`;

    const client = new Client({
      webSocketFactory: () => {
        const SockJSClass = (SockJS as any)?.default || SockJS;
        return new SockJSClass(wsUrl);
      },
      connectHeaders: {
        Authorization: token.startsWith("Bearer ") ? token : `Bearer ${token}`,
      },
      reconnectDelay: 5000,
      heartbeatIncoming: 4000,
      heartbeatOutgoing: 4000,
    });

    let notifSub: StompSubscription | null = null;

    client.onConnect = () => {
      notifSub?.unsubscribe();
      const destination = `/topic/user/${user.id}/notifications`;
      notifSub = client.subscribe(destination, (message: IMessage) => {
        try {
          const newNotif: AppNotification = JSON.parse(message.body);
          if (!newNotif || !newNotif.id || newNotif.recipientUserId !== user.id) return;

          // Prevent duplicate handling
          if (processedNotifIdsRef.current.has(newNotif.id)) {
            return;
          }
          processedNotifIdsRef.current.add(newNotif.id);

          setNotifications((prev) => [newNotif, ...prev]);
          if (!newNotif.isRead) {
            setUnreadCount((prev) => prev + 1);
          }
        } catch (err) {
          console.error("[Notifications WebSocket] Parse error", err);
        }
      }, { id: `user-notifications-${user.id}` });
      fetchNotifications();
      fetchUnreadCount();
    };

    client.onStompError = (frame) => {
      const errorMsg = frame.headers?.["message"] || "";
      console.error("[Notifications WebSocket] STOMP error:", errorMsg, frame.body);
      if (
        errorMsg.includes("Forbidden") ||
        errorMsg.includes("Unauthorized") ||
        errorMsg.includes("JWT")
      ) {
        client.reconnectDelay = 0;
        client.deactivate();
      }
    };

    client.activate();

    return () => {
      if (notifSub) {
        notifSub.unsubscribe();
        notifSub = null;
      }
      if (client.active) {
        client.deactivate();
      }
    };
  }, [user?.id]);

  return {
    notifications,
    unreadCount,
    loading,
    markAsRead,
    markAllAsRead,
    deleteNotification,
    refresh: () => {
      fetchNotifications();
      fetchUnreadCount();
    },
  };
};


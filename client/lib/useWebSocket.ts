
"use client";

import { useEffect, useRef, useState } from "react";
import { Client, IMessage, StompSubscription } from "@stomp/stompjs";
import SockJS from "sockjs-client";
import { clearAuthStorage, getValidAuthToken } from "./authUtils";

export interface WebSocketEventPayload<T = any> {
  eventId: string;
  eventType: string;
  projectId: string;
  payload: T;
  timestamp: number;
}

export interface ProjectCollaboratorPresence {
  userId: string;
  displayName: string;
}

export type PresenceConnectionState =
  | "loading"
  | "online"
  | "disconnected"
  | "revoked";

interface UseWebSocketOptions {
  projectId?: string | null;
  userId?: string | null;
  onIssueEvent?: (event: WebSocketEventPayload) => void;
  onSprintEvent?: (event: WebSocketEventPayload) => void;
  onProjectEvent?: (event: WebSocketEventPayload) => void;
  onReconnect?: () => void;
  onAccessRevoked?: (projectId: string) => void;
}

export const useWebSocket = ({
  projectId,
  userId,
  onIssueEvent,
  onSprintEvent,
  onProjectEvent,
  onReconnect,
  onAccessRevoked,
}: UseWebSocketOptions) => {
  const [isConnected, setIsConnected] = useState(false);
  const [isAccessRevoked, setIsAccessRevoked] = useState(false);
  const [collaborators, setCollaborators] =
    useState<ProjectCollaboratorPresence[]>([]);
  const [presenceState, setPresenceState] =
    useState<PresenceConnectionState>("disconnected");

  const clientRef = useRef<Client | null>(null);
  const processedEventIdsRef = useRef<Set<string>>(new Set());

  const onIssueEventRef = useRef(onIssueEvent);
  const onSprintEventRef = useRef(onSprintEvent);
  const onProjectEventRef = useRef(onProjectEvent);
  const onReconnectRef = useRef(onReconnect);
  const onAccessRevokedRef = useRef(onAccessRevoked);

  useEffect(() => {
    onIssueEventRef.current = onIssueEvent;
    onSprintEventRef.current = onSprintEvent;
    onProjectEventRef.current = onProjectEvent;
    onReconnectRef.current = onReconnect;
    onAccessRevokedRef.current = onAccessRevoked;
  }, [
    onIssueEvent,
    onSprintEvent,
    onProjectEvent,
    onReconnect,
    onAccessRevoked,
  ]);

  useEffect(() => {
    if (typeof window === "undefined") return;

    if (!projectId) {
      setIsConnected(false);
      setCollaborators([]);
      setPresenceState("disconnected");
      return;
    }

    setIsAccessRevoked(false);
    setCollaborators([]);
    setPresenceState("loading");

    const token = getValidAuthToken();

    if (!token) {
      console.warn("[WebSocket] No valid JWT token found, skipping connection");
      setIsConnected(false);
      setPresenceState("disconnected");
      return;
    }

    const baseUrl =
      process.env.NEXT_PUBLIC_BACKEND_URL ||
      process.env.NEXT_PUBLIC_API_URL ||
      process.env.API_BASE_URL ||
      "http://localhost:8080";

    const wsUrl = `${baseUrl.replace(/\/$/, "")}/ws`;

    const client = new Client({
      webSocketFactory: () => {
        const SockJSClass = (SockJS as any)?.default || SockJS;
        return new SockJSClass(wsUrl);
      },
      connectHeaders: {
        Authorization: token.startsWith("Bearer ")
          ? token
          : `Bearer ${token}`,
      },
      reconnectDelay: 5000,
      heartbeatIncoming: 4000,
      heartbeatOutgoing: 4000,
      debug: (msg: string) => {
        if (process.env.NODE_ENV !== "production") {
          // console.debug("[STOMP]", msg);
        }
      },
    });

    let issueSub: StompSubscription | null = null;
    let sprintSub: StompSubscription | null = null;
    let projectSub: StompSubscription | null = null;
    let accessSub: StompSubscription | null = null;
    let presenceSub: StompSubscription | null = null;
    let presenceHeartbeatTimer: number | null = null;
    let disposed = false;
    let accessRevocationHandled = false;

    const handleAccessRevoked = () => {
      if (disposed || accessRevocationHandled) return;

      accessRevocationHandled = true;
      setIsConnected(false);
      setIsAccessRevoked(true);
      setCollaborators([]);
      setPresenceState("revoked");

      onAccessRevokedRef.current?.(projectId);

      client.reconnectDelay = 0;

      if (presenceHeartbeatTimer !== null) {
        window.clearInterval(presenceHeartbeatTimer);
        presenceHeartbeatTimer = null;
      }

      void client.deactivate();
    };

    const handleMessage = (
      message: IMessage,
      callback?: (event: WebSocketEventPayload) => void
    ) => {
      try {
        const parsed: WebSocketEventPayload = JSON.parse(message.body);

        if (!parsed) return;
        if (parsed.projectId !== projectId) return;

        if (parsed.eventId) {
          if (processedEventIdsRef.current.has(parsed.eventId)) {
            return;
          }

          processedEventIdsRef.current.add(parsed.eventId);

          if (processedEventIdsRef.current.size > 500) {
            const firstKey = processedEventIdsRef.current.values().next().value;

            if (firstKey) {
              processedEventIdsRef.current.delete(firstKey);
            }
          }
        }

        callback?.(parsed);
      } catch (err) {
        console.error("[WebSocket] Failed to parse message body:", err);
      }
    };

    client.onConnect = () => {
      if (disposed) return;

      issueSub?.unsubscribe();
      sprintSub?.unsubscribe();
      projectSub?.unsubscribe();
      accessSub?.unsubscribe();
      presenceSub?.unsubscribe();

      if (presenceHeartbeatTimer !== null) {
        window.clearInterval(presenceHeartbeatTimer);
        presenceHeartbeatTimer = null;
      }

      issueSub = null;
      sprintSub = null;
      projectSub = null;
      accessSub = null;
      presenceSub = null;

      setIsConnected(true);
      setCollaborators([]);
      setPresenceState("loading");

      console.info(`[WebSocket] Connected for project: ${projectId}`);

      issueSub = client.subscribe(
        `/topic/project/${projectId}/issues`,
        (message: IMessage) => {
          handleMessage(message, onIssueEventRef.current);
        },
        { id: `project-issues-${projectId}` }
      );

      sprintSub = client.subscribe(
        `/topic/project/${projectId}/sprints`,
        (message: IMessage) => {
          handleMessage(message, onSprintEventRef.current);
        },
        { id: `project-sprints-${projectId}` }
      );

      projectSub = client.subscribe(
        `/topic/project/${projectId}`,
        (message: IMessage) => {
          handleMessage(message, onProjectEventRef.current);
        },
        { id: `project-root-${projectId}` }
      );

      presenceSub = client.subscribe(
        `/topic/project/${projectId}/presence`,
        (message: IMessage) => {
          try {
            const snapshot = JSON.parse(message.body);

            if (
              snapshot?.eventType !== "PRESENCE_SNAPSHOT" ||
              snapshot?.projectId !== projectId ||
              !Array.isArray(snapshot?.collaborators)
            ) {
              return;
            }

            const uniqueCollaborators =
              new Map<string, ProjectCollaboratorPresence>();

            for (const collaborator of snapshot.collaborators) {
              if (
                typeof collaborator?.userId === "string" &&
                typeof collaborator?.displayName === "string"
              ) {
                uniqueCollaborators.set(collaborator.userId, {
                  userId: collaborator.userId,
                  displayName: collaborator.displayName,
                });
              }
            }

            setCollaborators(Array.from(uniqueCollaborators.values()));
            setPresenceState("online");
          } catch (err) {
            console.error(
              "[WebSocket] Failed to process project presence:",
              err
            );
          }
        },
        { id: `project-presence-${projectId}` }
      );

      const sendPresenceHeartbeat = () => {
        if (!client.connected || disposed || accessRevocationHandled) return;

        client.publish({
          destination: `/app/project/${projectId}/presence/heartbeat`,
          body: "",
        });
      };

      sendPresenceHeartbeat();

      presenceHeartbeatTimer = window.setInterval(
        sendPresenceHeartbeat,
        15_000
      );

      if (userId) {
        accessSub = client.subscribe(
          `/topic/user/${userId}/access`,
          (message: IMessage) => {
            try {
              const notice = JSON.parse(message.body);

              if (
                notice?.eventType !== "PROJECT_ACCESS_REVOKED" ||
                notice?.projectId !== projectId
              ) {
                return;
              }

              handleAccessRevoked();
            } catch (err) {
              console.error(
                "[WebSocket] Failed to process access revocation:",
                err
              );
            }
          },
          { id: `project-access-${userId}-${projectId}` }
        );
      }

      onReconnectRef.current?.();
    };

    client.onDisconnect = () => {
      if (!disposed) {
        setIsConnected(false);

        if (!accessRevocationHandled) {
          setCollaborators([]);
          setPresenceState("disconnected");
        }
      }

      console.info("[WebSocket] Disconnected");
    };

    client.onWebSocketClose = () => {
      if (!disposed) {
        setIsConnected(false);

        if (!accessRevocationHandled) {
          setCollaborators([]);
          setPresenceState("disconnected");
        }
      }
    };

    client.onStompError = (frame) => {
      setIsConnected(false);

      if (!accessRevocationHandled) {
        setCollaborators([]);
        setPresenceState("disconnected");
      }

      const errorMessage =
        `${frame.headers?.["message"] || ""} ${frame.body || ""}`;
      const normalizedErrorMessage = errorMessage.toLowerCase();

      console.error("[WebSocket] STOMP error:", errorMessage, frame.body);

      if (
        normalizedErrorMessage.includes("unauthorized") ||
        normalizedErrorMessage.includes("jwt")
      ) {
        clearAuthStorage();
        window.location.href = "/login?expired=true";
        return;
      }

      if (
        normalizedErrorMessage.includes("forbidden") ||
        normalizedErrorMessage.includes("does not have access")
      ) {
        console.warn(
          `[WebSocket] Access denied for project ${projectId}. Stopping reconnection to prevent loop.`
        );

        if (projectId) {
          handleAccessRevoked();
        }
      }
    };

    client.onWebSocketError = (event) => {
      setIsConnected(false);
      console.warn("[WebSocket] Transport error:", event);
    };

    client.activate();
    clientRef.current = client;

    return () => {
      disposed = true;

      issueSub?.unsubscribe();
      sprintSub?.unsubscribe();
      projectSub?.unsubscribe();
      accessSub?.unsubscribe();
      presenceSub?.unsubscribe();

      if (presenceHeartbeatTimer !== null) {
        window.clearInterval(presenceHeartbeatTimer);
        presenceHeartbeatTimer = null;
      }

      if (client.active) {
        void client.deactivate();
      }

      setIsConnected(false);
      setCollaborators([]);
      setPresenceState("disconnected");
      clientRef.current = null;
    };
  }, [projectId, userId]);

  return {
    isConnected,
    isAccessRevoked,
    collaborators,
    presenceState,
    client: clientRef.current,
  };
};

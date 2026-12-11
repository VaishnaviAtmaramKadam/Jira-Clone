"use client";

import React, { createContext, useContext, useEffect, useState } from "react";
import {
  clearAuthStorage,
  getValidAuthToken,
  isTokenValid,
} from "./authUtils";

export type User = {
  id: string;
  name: string;
  email: string;
  role: string;
  avatar?: string;
  group?: string;
  token?: string;
  createdAt?: any;
  pendingEmail?: string;
  emailNotificationsEnabled?: boolean;
};

export type Project = {
  id: string;
  name: string;
  key?: string;
  ownerId?: string;
  projectManagerId?: string;
  projectManagerName?: string;
  memberIds?: string[];
  description?: string;
};

type AuthContextType = {
  user: User | null;
  isAuthenticated: boolean;
  isAuthLoading: boolean;
  login: (user: User) => void;
  logout: () => void;
  updateUser: (updatedData: Partial<User>) => void;
  selectedProject: Project | null;
  setSelectedProject: (Project: Project | null) => void;
};

const AuthContext = createContext<AuthContextType | undefined>(undefined);

export const AuthProvider = ({ children }: { children: React.ReactNode }) => {
  // Synchronous initial state from localStorage to prevent race conditions on refresh
  const [user, setUser] = useState<User | null>(() => {
    if (typeof window === "undefined") return null;
    try {
      const userStr = localStorage.getItem("user");
      if (!userStr) return null;
      const parsedUser: User = JSON.parse(userStr);
      const token = getValidAuthToken(parsedUser.id);
      if (!token) {
        clearAuthStorage();
        return null;
      }
      parsedUser.token = token;
      return parsedUser;
    } catch (e) {
      clearAuthStorage();
      return null;
    }
  });

  const [selectedProject, setSelectedProject] = useState<Project | null>(() => {
    if (typeof window === "undefined") return null;
    try {
      const stored = localStorage.getItem("selectedProject");
      return stored ? JSON.parse(stored) : null;
    } catch {
      return null;
    }
  });

  const [isAuthLoading, setIsAuthLoading] = useState(false);

  // Reconcile and validate token on first client mount
  useEffect(() => {
    try {
      const storedUserStr = localStorage.getItem("user");
      if (storedUserStr) {
        const parsedUser: User = JSON.parse(storedUserStr);
        const validToken = getValidAuthToken(parsedUser.id);

        if (!validToken) {
          console.warn("[AuthContext] Session expired or invalid on mount. Logging out.");
          logout();
        } else {
          // Ensure user has valid token and localStorage has valid token
          if (!user || user.id !== parsedUser.id || user.token !== validToken) {
            parsedUser.token = validToken;
            setUser(parsedUser);
          }
          localStorage.setItem("token", validToken);
        }
      } else {
        // No stored user, ensure all tokens are cleared
        clearAuthStorage();
        if (user) setUser(null);
      }
    } catch (err) {
      console.error("[AuthContext] Error validating user on mount", err);
      logout();
    }
  }, []);

  const login = (userData: User) => {
    if (!userData) return;
    const token = userData.token || localStorage.getItem("token") || undefined;
    const userWithToken: User = { ...userData, token };

    setUser(userWithToken);
    localStorage.setItem("user", JSON.stringify(userWithToken));
    if (token) {
      localStorage.setItem("token", token);
    }
  };

  const logout = () => {
    setUser(null);
    setSelectedProject(null);
    clearAuthStorage();
  };

  const updateUser = (updatedData: Partial<User>) => {
    setUser((prev) => {
      if (!prev) return null;
      const merged: User = { ...prev, ...updatedData };
      // Preserve active token if updatedData did not include one
      if (!merged.token && prev.token) {
        merged.token = prev.token;
      }
      localStorage.setItem("user", JSON.stringify(merged));
      if (merged.token) {
        localStorage.setItem("token", merged.token);
      }
      return merged;
    });
  };

  const handleslecteproject = (project: Project | null) => {
    setSelectedProject(project);
    if (project) {
      localStorage.setItem("selectedProject", JSON.stringify(project));
    } else {
      localStorage.removeItem("selectedProject");
    }
  };

  return (
    <AuthContext.Provider
      value={{
        user,
        isAuthenticated: !!user && !!user.token && isTokenValid(user.token),
        isAuthLoading,
        login,
        logout,
        updateUser,
        selectedProject,
        setSelectedProject: handleslecteproject,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
};

export const useAuth = () => {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error("useAuth must be used inside AuthProvider");
  return ctx;
};

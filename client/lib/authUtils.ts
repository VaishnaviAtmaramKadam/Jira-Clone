/**
 * Utility functions for client-side JWT token handling, validation, and extraction.
 */

export interface DecodedJwt {
  sub: string;
  email?: string;
  name?: string;
  role?: string;
  exp?: number;
  iat?: number;
}

/**
 * Decodes a JWT token without verifying cryptographic signature.
 */
export const decodeToken = (token: string | null | undefined): DecodedJwt | null => {
  if (!token || typeof token !== "string") return null;
  const parts = token.trim().split(".");
  if (parts.length !== 3) return null;
  try {
    const base64Url = parts[1];
    const base64 = base64Url.replace(/-/g, "+").replace(/_/g, "/");
    const jsonPayload = decodeURIComponent(
      atob(base64)
        .split("")
        .map((c) => "%" + ("00" + c.charCodeAt(0).toString(16)).slice(-2))
        .join("")
    );
    return JSON.parse(jsonPayload);
  } catch (err) {
    return null;
  }
};

/**
 * Checks whether a token exists and has not expired (with 10-second skew allowance).
 */
export const isTokenValid = (token: string | null | undefined): boolean => {
  if (!token || typeof token !== "string") return false;
  const decoded = decodeToken(token);
  if (!decoded || !decoded.sub) return false;
  if (typeof decoded.exp === "number") {
    // Current time in milliseconds vs exp in milliseconds
    return Date.now() < (decoded.exp * 1000 - 10000);
  }
  return true;
};

/**
 * Clears all authentication-related keys from localStorage.
 */
export const clearAuthStorage = () => {
  if (typeof window === "undefined") return;
  try {
    localStorage.removeItem("token");
    localStorage.removeItem("user");
    localStorage.removeItem("selectedProject");
  } catch (e) {
    // ignore
  }
};

/**
 * Retrieves the current valid JWT authentication token from localStorage.
 * Ensures synchronization between `token` key and `user.token`.
 * If expectedUserId is provided, ensures the token matches that user.
 */
export const getValidAuthToken = (expectedUserId?: string): string | null => {
  if (typeof window === "undefined") return null;

  try {
    let token = localStorage.getItem("token");
    const userStr = localStorage.getItem("user");

    let parsedUser: any = null;
    if (userStr) {
      try {
        parsedUser = JSON.parse(userStr);
      } catch {
        parsedUser = null;
      }
    }

    // If no direct token in localStorage("token"), check parsedUser.token
    if (!token && parsedUser?.token) {
      token = parsedUser.token;
      if (token && isTokenValid(token)) {
        localStorage.setItem("token", token);
      }
    }

    if (!token) return null;

    // Validate token expiry & structure
    if (!isTokenValid(token)) {
      console.warn("[Auth] Token expired or invalid, clearing stale credentials");
      clearAuthStorage();
      return null;
    }

    // Check user ID consistency to prevent cross-account token pollution
    const decoded = decodeToken(token);
    const targetUserId = expectedUserId || parsedUser?.id;
    if (targetUserId && decoded?.sub && decoded.sub !== targetUserId) {
      console.warn(
        `[Auth] Token user ID (${decoded.sub}) does not match expected user (${targetUserId}). Reconciling...`
      );
      // Check if parsedUser has their own valid token
      if (
        parsedUser?.token &&
        parsedUser.id === targetUserId &&
        isTokenValid(parsedUser.token)
      ) {
        const userDecoded = decodeToken(parsedUser.token);
        if (userDecoded?.sub === targetUserId) {
          localStorage.setItem("token", parsedUser.token);
          return parsedUser.token;
        }
      }
      // If mismatch cannot be reconciled, clear stale storage to prevent unauthorized calls
      clearAuthStorage();
      return null;
    }

    return token;
  } catch (e) {
    console.error("[Auth] Error reading auth token", e);
    return null;
  }
};

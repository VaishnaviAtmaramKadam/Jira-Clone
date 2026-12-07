import axios from "axios";
import { clearAuthStorage, getValidAuthToken } from "./authUtils";

const axiosInstance = axios.create({
  baseURL: process.env.NEXT_PUBLIC_BACKEND_URL || "http://localhost:8080",
  headers: {
    "Content-Type": "application/json",
  },
});

axiosInstance.interceptors.request.use((config) => {
  if (typeof window !== "undefined") {
    const token = getValidAuthToken();
    if (token) {
      config.headers.Authorization = `Bearer ${token}`;
    }
  }
  return config;
});

axiosInstance.interceptors.response.use(
  (response) => response,
  (error) => {
    if (error.response?.status === 401) {
      if (typeof window !== "undefined") {
        console.warn(
          "[Axios] Received 401 Unauthorized response. Session expired or credentials invalid."
        );
        clearAuthStorage();
        const publicPages = ["/login", "/setup-project", "/reset-password"];
        if (!publicPages.includes(window.location.pathname)) {
          window.location.href = "/login?expired=true";
        }
      }
    }
    return Promise.reject(error);
  }
);

export default axiosInstance;

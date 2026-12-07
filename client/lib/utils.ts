import { clsx, type ClassValue } from "clsx"
import { twMerge } from "tailwind-merge"

export function cn(...inputs: ClassValue[]) {
  return twMerge(clsx(inputs))
}

export function getAvatarUrl(avatar?: string | null): string {
  if (!avatar) return "/placeholder.svg";
  if (avatar.startsWith("/api/uploads/")) {
    const backendUrl = process.env.NEXT_PUBLIC_BACKEND_URL || "http://localhost:8080";
    return `${backendUrl}${avatar}`;
  }
  return avatar;
}

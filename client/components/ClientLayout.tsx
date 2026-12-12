"use client";

import React, { useEffect, useState } from "react";
import { usePathname, useRouter } from "next/navigation";
import { useAuth } from "@/lib/AuthContext";
import Sidebar from "./Sidebar";

const ClientLayout = ({ children }: { children: React.ReactNode }) => {
  const pathname = usePathname();
  const router = useRouter();
  const { isAuthenticated, isAuthLoading } = useAuth();
  const [isMounted, setIsMounted] = useState(false);

  useEffect(() => {
    setIsMounted(true);
  }, []);

  useEffect(() => {
    if (!isMounted || isAuthLoading) return;

    const publicPages = ["/login", "/setup-project", "/reset-password", "/verify-email"];
    const isPublic = publicPages.includes(pathname);

    if (!isAuthenticated && !isPublic) {
      router.push("/login");
    }

    if (isAuthenticated && (pathname === "/login" || pathname === "/reset-password")) {
      router.push("/");
    }
  }, [isAuthenticated, isAuthLoading, isMounted, pathname, router]);

  if (!isMounted || isAuthLoading) {
    return <div className="h-screen w-screen bg-white" />;
  }

  const isAuthPage =
    pathname === "/login" ||
    pathname === "/setup-project" ||
    pathname === "/reset-password" ||
    pathname === "/verify-email";

  return isAuthPage ? (
    children
  ) : (
    <div className="flex min-h-screen bg-white">
      <Sidebar />
      <main className="flex-1 overflow-x-hidden">{children}</main>
    </div>
  );
};

export default ClientLayout;

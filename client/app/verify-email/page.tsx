"use client";

import { useEffect, useState } from "react";
import axiosInstance from "@/lib/Axiosinstance";

type Status = "loading" | "success" | "error";

export default function VerifyEmailPage() {
  const [status, setStatus] = useState<Status>("loading");
  const [message, setMessage] = useState("Verifying your new email address...");

  useEffect(() => {
    let active = true;
    const token = new URLSearchParams(window.location.search).get("token");

    if (!token) {
      setStatus("error");
      setMessage("The verification link is missing its token. Please request a new email verification link.");
      return;
    }

    axiosInstance.post("/api/users/verify-email", { token })
      .then(() => {
        if (!active) return;
        setStatus("success");
        setMessage("Your new email address has been verified and updated successfully. You can now sign in using it.");
      })
      .catch((error) => {
        if (!active) return;
        const serverMessage = error?.response?.data?.message || error?.response?.data?.error;
        setStatus("error");
        setMessage(serverMessage || "This verification link is invalid or has expired. Please request a new verification email.");
      });

    return () => { active = false; };
  }, []);

  return (
    <main className="flex min-h-[70vh] items-center justify-center bg-[#F4F5F7] p-4">
      <section className="w-full max-w-lg rounded-xl border border-[#DFE1E6] bg-white p-6 text-center shadow-sm">
        <div className={`mx-auto mb-4 flex h-12 w-12 items-center justify-center rounded-full text-xl font-bold ${status === "success" ? "bg-emerald-100 text-emerald-700" : status === "error" ? "bg-red-100 text-red-700" : "bg-blue-100 text-blue-700"}`}>
          {status === "loading" ? "…" : status === "success" ? "✓" : "!"}
        </div>
        <h1 className="mb-2 text-xl font-bold text-[#172B4D]">
          {status === "loading" ? "Verifying Email" : status === "success" ? "Email Verified" : "Verification Failed"}
        </h1>
        <p className="text-sm leading-6 text-[#5E6C84]" role="status" aria-live="polite">{message}</p>
        {status !== "loading" && (
          <a href="/login" className="mt-6 inline-flex rounded-md bg-[#0052CC] px-4 py-2 text-sm font-medium text-white hover:bg-[#0747A6]">
            Go to Login
          </a>
        )}
      </section>
    </main>
  );
}

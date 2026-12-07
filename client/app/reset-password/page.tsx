
"use client";

import React, { Suspense, useEffect, useState } from "react";
import { useRouter, useSearchParams } from "next/navigation";
import { Button } from "@/components/ui/button";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import axiosInstance from "@/lib/Axiosinstance";
import {
  AlertCircle,
  ArrowRight,
  CheckCircle2,
  Eye,
  EyeOff,
  FolderKanban,
  KeyRound,
} from "lucide-react";

const ResetPasswordContent = () => {
  const router = useRouter();
  const searchParams = useSearchParams();
  const token = searchParams.get("token") || "";

  const [newPassword, setNewPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [showNewPassword, setShowNewPassword] = useState(false);
  const [showConfirmPassword, setShowConfirmPassword] = useState(false);

  const [isVerifying, setIsVerifying] = useState(true);
  const [isTokenValid, setIsTokenValid] = useState(false);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState(false);

  useEffect(() => {
    let cancelled = false;

    if (!token) {
      setIsVerifying(false);
      setIsTokenValid(false);
      setError(
        "No reset token provided. Please check the link from your email."
      );
      return;
    }

    const checkToken = async () => {
      try {
        const res = await axiosInstance.get(
          `/api/users/verify-reset-token?token=${encodeURIComponent(token)}`
        );

        if (cancelled) return;

        if (res.data?.valid) {
          setIsTokenValid(true);
          setError("");
        } else {
          setIsTokenValid(false);
          setError(
            "This password reset link is invalid or has expired (links expire after 15 minutes). Please request a new link."
          );
        }
      } catch {
        if (cancelled) return;

        setIsTokenValid(false);
        setError(
          "Unable to verify password reset link. It may be expired or already used."
        );
      } finally {
        if (!cancelled) {
          setIsVerifying(false);
        }
      }
    };

    checkToken();

    return () => {
      cancelled = true;
    };
  }, [token]);

  const handleSubmit = async (e: React.FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    setError("");

    if (newPassword.length < 6) {
      setError("Password must be at least 6 characters long.");
      return;
    }

    if (newPassword !== confirmPassword) {
      setError("Passwords do not match. Please re-enter.");
      return;
    }

    if (isSubmitting) return;

    try {
      setIsSubmitting(true);

      await axiosInstance.post("/api/users/reset-password", {
        token,
        newPassword,
      });

      setSuccess(true);

      setTimeout(() => {
        router.push("/login");
      }, 3000);
    } catch (err: any) {
      setError(
        err.response?.data?.message ||
          err.response?.data?.error ||
          "Failed to reset password. The link may have expired."
      );
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <main className="flex min-h-screen items-center justify-center overflow-y-auto bg-gradient-to-br from-[#F4F5F7] via-[#DEEBFF] to-[#EAE6FF] px-3 py-8 sm:px-6 sm:py-10">
      <Card className="w-full max-w-md border-none shadow-lg sm:shadow-xl">
        <CardHeader className="space-y-3 pb-4 text-center sm:space-y-4 sm:pb-6">
          <div className="mb-1 flex justify-center">
            <div className="flex h-12 w-12 items-center justify-center rounded-xl bg-[#0052CC] text-white shadow-lg sm:h-14 sm:w-14">
              <FolderKanban className="h-6 w-6 sm:h-7 sm:w-7" />
            </div>
          </div>

          <CardTitle className="text-xl font-bold text-[#172B4D] sm:text-2xl">
            Reset Your Password
          </CardTitle>

          <CardDescription className="text-xs leading-relaxed text-[#5E6C84] sm:text-sm">
            Choose a new, strong password to secure your Jira account.
          </CardDescription>
        </CardHeader>

        <CardContent className="p-4 pt-0 sm:p-6 sm:pt-0">
          {isVerifying ? (
            <div className="flex flex-col items-center justify-center space-y-3 py-8">
              <div className="h-8 w-8 animate-spin rounded-full border-2 border-[#0052CC] border-t-transparent" />
              <p className="text-center text-xs text-[#5E6C84] sm:text-sm">
                Verifying password reset link...
              </p>
            </div>
          ) : success ? (
            <div className="space-y-4 py-4 text-center">
              <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-full bg-emerald-100 text-emerald-600">
                <CheckCircle2 className="h-7 w-7" />
              </div>

              <div>
                <h3 className="text-base font-bold text-[#172B4D] sm:text-lg">
                  Password Reset Successful!
                </h3>

                <p className="mt-2 text-xs leading-relaxed text-[#5E6C84] sm:text-sm">
                  Your password has been securely updated. Redirecting you to
                  login in 3 seconds...
                </p>
              </div>

              <Button
                className="h-10 w-full bg-[#0052CC] text-xs text-white hover:bg-[#0747A6] sm:text-sm"
                onClick={() => router.push("/login")}
              >
                Go to Login Now
                <ArrowRight className="ml-2 h-4 w-4" />
              </Button>
            </div>
          ) : !isTokenValid ? (
            <div className="space-y-4 py-2">
              <div className="flex items-start gap-2.5 rounded-lg border border-red-200 bg-red-50 p-3 text-xs leading-relaxed text-red-800 sm:text-sm">
                <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />

                <div className="min-w-0 space-y-1">
                  <p className="font-bold">Link Invalid or Expired</p>
                  <p className="break-words">{error}</p>
                </div>
              </div>

              <Button
                className="h-10 w-full bg-[#0052CC] text-xs text-white hover:bg-[#0747A6]"
                onClick={() => router.push("/login")}
              >
                Back to Login
              </Button>
            </div>
          ) : (
            <form onSubmit={handleSubmit} className="space-y-4">
              {error && (
                <div
                  role="alert"
                  className="flex items-start gap-2 rounded-md border border-red-200 bg-red-50 p-3 text-xs leading-relaxed text-red-800"
                >
                  <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
                  <span className="break-words">{error}</span>
                </div>
              )}

              <div className="space-y-2">
                <label
                  htmlFor="new-password"
                  className="block text-xs font-semibold text-[#172B4D]"
                >
                  New Password
                </label>

                <div className="relative">
                  <Input
                    id="new-password"
                    type={showNewPassword ? "text" : "password"}
                    autoComplete="new-password"
                    value={newPassword}
                    onChange={(e) => {
                      setNewPassword(e.target.value);
                      setError("");
                    }}
                    placeholder="Enter at least 6 characters"
                    minLength={6}
                    className="h-10 w-full border-[#DFE1E6] pr-10 text-sm focus-visible:ring-[#0052CC]"
                    required
                  />

                  <button
                    type="button"
                    onClick={() => setShowNewPassword((prev) => !prev)}
                    aria-label={
                      showNewPassword ? "Hide new password" : "Show new password"
                    }
                    className="absolute right-3 top-1/2 -translate-y-1/2 text-gray-400 hover:text-gray-600"
                  >
                    {showNewPassword ? (
                      <EyeOff className="h-4 w-4" />
                    ) : (
                      <Eye className="h-4 w-4" />
                    )}
                  </button>
                </div>
              </div>

              <div className="space-y-2">
                <label
                  htmlFor="confirm-password"
                  className="block text-xs font-semibold text-[#172B4D]"
                >
                  Confirm New Password
                </label>

                <div className="relative">
                  <Input
                    id="confirm-password"
                    type={showConfirmPassword ? "text" : "password"}
                    autoComplete="new-password"
                    value={confirmPassword}
                    onChange={(e) => {
                      setConfirmPassword(e.target.value);
                      setError("");
                    }}
                    placeholder="Re-enter your new password"
                    minLength={6}
                    className="h-10 w-full border-[#DFE1E6] pr-10 text-sm focus-visible:ring-[#0052CC]"
                    required
                  />

                  <button
                    type="button"
                    onClick={() => setShowConfirmPassword((prev) => !prev)}
                    aria-label={
                      showConfirmPassword
                        ? "Hide confirm password"
                        : "Show confirm password"
                    }
                    className="absolute right-3 top-1/2 -translate-y-1/2 text-gray-400 hover:text-gray-600"
                  >
                    {showConfirmPassword ? (
                      <EyeOff className="h-4 w-4" />
                    ) : (
                      <Eye className="h-4 w-4" />
                    )}
                  </button>
                </div>
              </div>

              <Button
                type="submit"
                disabled={
                  isSubmitting || !newPassword || !confirmPassword
                }
                className="h-10 w-full bg-[#0052CC] text-xs text-white shadow transition-colors hover:bg-[#0747A6] sm:text-sm"
              >
                <KeyRound className="mr-2 h-4 w-4" />
                {isSubmitting ? "Resetting Password..." : "Reset Password"}
              </Button>

              <div className="pt-2 text-center">
                <button
                  type="button"
                  onClick={() => router.push("/login")}
                  className="text-xs text-[#0052CC] hover:underline sm:text-sm"
                >
                  Remember your password? Log in
                </button>
              </div>
            </form>
          )}
        </CardContent>
      </Card>
    </main>
  );
};

export default function ResetPasswordPage() {
  return (
    <Suspense
      fallback={
        <div className="flex min-h-screen items-center justify-center bg-[#F4F5F7]">
          <div className="h-8 w-8 animate-spin rounded-full border-2 border-[#0052CC] border-t-transparent" />
        </div>
      }
    >
      <ResetPasswordContent />
    </Suspense>
  );
}

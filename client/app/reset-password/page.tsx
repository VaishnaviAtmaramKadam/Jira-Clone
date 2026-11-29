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
  Lock,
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

  // Verify token validity on initial render
  useEffect(() => {
    if (!token) {
      setIsVerifying(false);
      setIsTokenValid(false);
      setError("No reset token provided. Please check the link from your email.");
      return;
    }

    const checkToken = async () => {
      try {
        const res = await axiosInstance.get(
          `/api/users/verify-reset-token?token=${encodeURIComponent(token)}`
        );
        if (res.data?.valid) {
          setIsTokenValid(true);
          setError("");
        } else {
          setIsTokenValid(false);
          setError(
            "This password reset link is invalid or has expired (links expire after 15 minutes). Please request a new link."
          );
        }
      } catch (err) {
        setIsTokenValid(false);
        setError(
          "Unable to verify password reset link. It may be expired or already used."
        );
      } finally {
        setIsVerifying(false);
      }
    };

    checkToken();
  }, [token]);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError("");

    if (!newPassword || newPassword.length < 6) {
      setError("Password must be at least 6 characters long.");
      return;
    }

    if (newPassword !== confirmPassword) {
      setError("Passwords do not match. Please re-enter.");
      return;
    }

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
    <div className="min-h-screen bg-gradient-to-br from-[#F4F5F7] via-[#DEEBFF] to-[#EAE6FF] flex items-center justify-center p-4">
      <Card className="w-full max-w-md shadow-xl border-none">
        <CardHeader className="text-center pb-4">
          <div className="flex justify-center mb-3">
            <div className="h-12 w-12 rounded-xl bg-[#0052CC] text-white flex items-center justify-center shadow-lg">
              <FolderKanban className="h-6 w-6" />
            </div>
          </div>
          <CardTitle className="text-2xl font-bold text-[#172B4D]">
            Reset Your Password
          </CardTitle>
          <CardDescription className="text-xs text-[#5E6C84]">
            Choose a new, strong password to secure your Jira account
          </CardDescription>
        </CardHeader>

        <CardContent>
          {/* Loading verification state */}
          {isVerifying ? (
            <div className="flex flex-col items-center justify-center py-8 space-y-3">
              <div className="h-8 w-8 animate-spin rounded-full border-2 border-[#0052CC] border-t-transparent" />
              <p className="text-xs text-[#5E6C84]">
                Verifying password reset link...
              </p>
            </div>
          ) : success ? (
            /* Success confirmation state */
            <div className="space-y-4 py-4 text-center">
              <div className="h-12 w-12 rounded-full bg-emerald-100 text-emerald-600 flex items-center justify-center mx-auto">
                <CheckCircle2 className="h-7 w-7" />
              </div>
              <div>
                <h3 className="text-base font-bold text-[#172B4D]">
                  Password Reset Successful!
                </h3>
                <p className="text-xs text-[#5E6C84] mt-1">
                  Your password has been securely updated. Redirecting you to login in 3 seconds...
                </p>
              </div>
              <Button
                className="w-full bg-[#0052CC] text-white hover:bg-[#0747A6] text-xs h-9"
                onClick={() => router.push("/login")}
              >
                Go to Login Now
                <ArrowRight className="h-3.5 w-3.5 ml-1.5" />
              </Button>
            </div>
          ) : !isTokenValid ? (
            /* Invalid or expired token error state */
            <div className="space-y-4 py-2">
              <div className="flex items-start gap-2.5 rounded-lg bg-red-50 border border-red-200 p-3 text-xs text-red-800">
                <AlertCircle className="h-4 w-4 text-red-600 shrink-0 mt-0.5" />
                <div className="space-y-1">
                  <p className="font-bold">Link Invalid or Expired</p>
                  <p>{error}</p>
                </div>
              </div>
              <Button
                className="w-full bg-[#0052CC] text-white hover:bg-[#0747A6] text-xs h-9"
                onClick={() => router.push("/login")}
              >
                Back to Login
              </Button>
            </div>
          ) : (
            /* Valid token: Reset password form */
            <form onSubmit={handleSubmit} className="space-y-4">
              {error && (
                <div className="flex items-center gap-2 rounded-md bg-red-50 border border-red-200 p-2.5 text-xs text-red-800">
                  <AlertCircle className="h-4 w-4 text-red-600 shrink-0" />
                  <span>{error}</span>
                </div>
              )}

              <div>
                <label className="text-xs font-semibold text-[#172B4D] mb-1 block">
                  New Password
                </label>
                <div className="relative">
                  <Input
                    type={showNewPassword ? "text" : "password"}
                    value={newPassword}
                    onChange={(e) => {
                      setNewPassword(e.target.value);
                      setError("");
                    }}
                    placeholder="Enter at least 6 characters"
                    className="h-9 text-xs pr-9 border-[#DFE1E6] focus-visible:ring-[#0052CC]"
                    required
                  />
                  <button
                    type="button"
                    onClick={() => setShowNewPassword(!showNewPassword)}
                    className="absolute right-2.5 top-2.5 text-gray-400 hover:text-gray-600"
                  >
                    {showNewPassword ? (
                      <EyeOff className="h-4 w-4" />
                    ) : (
                      <Eye className="h-4 w-4" />
                    )}
                  </button>
                </div>
              </div>

              <div>
                <label className="text-xs font-semibold text-[#172B4D] mb-1 block">
                  Confirm New Password
                </label>
                <div className="relative">
                  <Input
                    type={showConfirmPassword ? "text" : "password"}
                    value={confirmPassword}
                    onChange={(e) => {
                      setConfirmPassword(e.target.value);
                      setError("");
                    }}
                    placeholder="Re-enter your new password"
                    className="h-9 text-xs pr-9 border-[#DFE1E6] focus-visible:ring-[#0052CC]"
                    required
                  />
                  <button
                    type="button"
                    onClick={() => setShowConfirmPassword(!showConfirmPassword)}
                    className="absolute right-2.5 top-2.5 text-gray-400 hover:text-gray-600"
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
                disabled={isSubmitting || !newPassword || !confirmPassword}
                className="w-full bg-[#0052CC] text-white hover:bg-[#0747A6] text-xs h-9 shadow transition-colors"
              >
                <KeyRound className="h-3.5 w-3.5 mr-1.5" />
                {isSubmitting ? "Resetting Password..." : "Reset Password"}
              </Button>

              <div className="text-center pt-2">
                <button
                  type="button"
                  onClick={() => router.push("/login")}
                  className="text-xs text-[#0052CC] hover:underline"
                >
                  Remember your password? Log in
                </button>
              </div>
            </form>
          )}
        </CardContent>
      </Card>
    </div>
  );
};

export default function ResetPasswordPage() {
  return (
    <Suspense
      fallback={
        <div className="min-h-screen bg-[#F4F5F7] flex items-center justify-center">
          <div className="h-8 w-8 animate-spin rounded-full border-2 border-[#0052CC] border-t-transparent" />
        </div>
      }
    >
      <ResetPasswordContent />
    </Suspense>
  );
}

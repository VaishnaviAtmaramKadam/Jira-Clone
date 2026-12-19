
"use client";

import { Button } from "@/components/ui/button";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { useAuth } from "@/lib/AuthContext";
import axiosInstance from "@/lib/Axiosinstance";
import {
  AlertCircle,
  ArrowRight,
  Eye,
  EyeOff,
  FolderKanban,
} from "lucide-react";
import { useRouter } from "next/navigation";
import React, { useEffect, useState } from "react";

const Page = () => {
  const router = useRouter();
  const { login } = useAuth();

  const [isSignUp, setIsSignUp] = useState(false);
  const [isReactivateAccount, setIsReactivateAccount] = useState(false);
  const [showPassword, setShowPassword] = useState(false);
  const [showForgotPassword, setShowForgotPassword] = useState(false);

  const [formData, setFormData] = useState({
    name: "",
    email: "",
    password: "",
  });

  const [isLoading, setIsLoading] = useState(false);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");
  const googleClientId = process.env.NEXT_PUBLIC_GOOGLE_CLIENT_ID;

  // Wake the Render backend while the user is entering login details.
  // This request runs in the background and never blocks the login form.
  useEffect(() => {
    axiosInstance.get("/health", { timeout: 20000 }).catch(() => {
      // The backend may still be starting up; login can proceed normally.
    });
  }, []);

  useEffect(() => {
    const params = new URLSearchParams(window.location.search);

    if (params.get("expired") === "true") {
      setError("Your session has expired. Please sign in to continue.");
    }
    if (params.get("deactivated") === "true") {
      setSuccess("Your account has been deactivated. You can reactivate it here whenever you are ready.");
    }
  }, []);

  const handleGoogleRedirect = () => {
    if (isLoading) return;
    setError("");
    setSuccess("");
    window.location.href = `${process.env.NEXT_PUBLIC_BACKEND_URL || "http://localhost:8080"}/api/users/google-oauth/start`;
  };

  useEffect(() => {
    const params = new URLSearchParams(window.location.search);
    const authCode = params.get("googleAuthCode");
    const authError = params.get("googleAuthError");
    if (authError) {
      setError("Google sign-in could not be completed. Please try again.");
      window.history.replaceState({}, "", "/login");
      return;
    }
    if (!authCode) return;
    window.history.replaceState({}, "", "/login");
    setIsLoading(true);
    axiosInstance.post("/api/users/google-oauth/exchange", { code: authCode })
      .then((res) => {
        login(res.data);
        window.history.replaceState({}, "", "/login");
        router.push("/");
      })
      .catch((err: any) => {
        setError(err.response?.data?.message || "Google sign-in failed. Please try again.");
        window.history.replaceState({}, "", "/login");
      })
      .finally(() => setIsLoading(false));
  }, [login, router]);

  const handleChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    const { name, value } = e.target;

    setFormData((prev) => ({
      ...prev,
      [name]: value,
    }));

    setError("");
    setSuccess("");
  };

  const handleSubmit = async (e: React.FormEvent<HTMLFormElement>) => {
    e.preventDefault();

    if (isLoading) return;

    setIsLoading(true);
    setError("");
    setSuccess("");

    try {
      if (isReactivateAccount) {
        const res = await axiosInstance.post("/api/users/reactivate", {
          email: formData.email,
          password: formData.password,
        });
        login(res.data);
        router.push("/");
      } else if (isSignUp) {
        const res = await axiosInstance.post("/api/users/signup", {
          name: formData.name,
          email: formData.email,
          password: formData.password,
          role: "USER",
          avatar: "https://i.pravatar.cc/150?u=john",
        });

        login(res.data);
        router.push("/setup-project");
      } else {
        const res = await axiosInstance.post("/api/users/login", {
          email: formData.email,
          password: formData.password,
        });

        login(res.data);
        router.push("/");
      }
    } catch (err: any) {
      setError(
        typeof err.response?.data === "string"
          ? err.response.data
          : err.response?.data?.message ||
              "Something went wrong. Please try again."
      );
    } finally {
      setIsLoading(false);
    }
  };

  const handleForgotPassword = async (
    e: React.FormEvent<HTMLFormElement>
  ) => {
    e.preventDefault();

    if (isLoading) return;

    setIsLoading(true);
    setError("");
    setSuccess("");

    try {
      await axiosInstance.post("/api/users/forgot-password", {
        email: formData.email.trim(),
      });

      setSuccess(
        "If an account exists with this email, a password reset link will be sent. Please check your inbox and spam folder."
      );
    } catch (err: any) {
      setError(
        err.response?.data?.message ||
          "Unable to process your request. Please try again."
      );
    } finally {
      setIsLoading(false);
    }
  };

  return (
    <>
    <main className="flex min-h-screen items-center justify-center overflow-y-auto bg-[#F4F5F7] px-3 py-8 sm:px-6 sm:py-10">
      <div className="w-full max-w-md space-y-5 sm:space-y-7">
        {/* Logo and Heading */}
        <div className="flex flex-col items-center gap-3 text-center sm:gap-4">
          <div className="flex h-12 w-12 items-center justify-center rounded-lg bg-[#0052CC] text-white shadow-sm sm:h-14 sm:w-14">
            <FolderKanban className="h-7 w-7 sm:h-8 sm:w-8" />
          </div>

          <h1 className="text-xl font-bold tracking-tight text-[#172B4D] sm:text-2xl">
            {showForgotPassword
              ? "Reset your password"
              : isReactivateAccount
                ? "Reactivate your account"
                : isSignUp
                  ? "Create your account"
                  : "Log in to your account"}
          </h1>
        </div>

        {/* Authentication Card */}
        <Card className="w-full border-none shadow-lg sm:shadow-xl">
          <CardHeader className="space-y-2 p-4 sm:p-6">
            <CardTitle className="text-lg">
              {showForgotPassword
                ? "Forgot Password"
                : isReactivateAccount
                  ? "Reactivate Account"
                  : isSignUp
                    ? "Get started"
                    : "Welcome back"}
            </CardTitle>

            <CardDescription className="text-xs leading-relaxed sm:text-sm">
              {showForgotPassword
                ? "Enter your registered email address to request a password reset."
                : isReactivateAccount
                  ? "Enter your registered email and password to reactivate your account."
                  : isSignUp
                    ? "Create an account to start managing your projects."
                    : "Enter your credentials to access your Jira projects."}
            </CardDescription>
          </CardHeader>

          <CardContent className="p-4 pt-0 sm:p-6 sm:pt-0">
            {!showForgotPassword && !isReactivateAccount && googleClientId && (
              <div className="mb-4 space-y-3">
                <Button type="button" onClick={handleGoogleRedirect} disabled={isLoading} className="w-full bg-white text-[#172B4D] border border-[#DFE1E6] hover:bg-[#F4F5F7]"><span className="flex items-center justify-center gap-2.5">{!isLoading && <svg aria-hidden="true" viewBox="0 0 48 48" className="h-[18px] w-[18px] shrink-0"><path fill="#4285F4" d="M43.6 24.5c0-1.6-.1-3.1-.4-4.5H24v8.5h11a9.4 9.4 0 0 1-4.1 6.2v5.2h6.7c3.9-3.6 6-8.9 6-15.4Z"/><path fill="#34A853" d="M24 44c5.5 0 10.1-1.8 13.5-4.9l-6.7-5.2c-1.8 1.2-4.1 2-6.8 2-5.2 0-9.6-3.5-11.2-8.2H5.9v5.3A20 20 0 0 0 24 44Z"/><path fill="#FBBC05" d="M12.8 27.7a12 12 0 0 1 0-7.4V15H5.9a20 20 0 0 0 0 18l6.9-5.3Z"/><path fill="#EA4335" d="M24 12.1c3 0 5.7 1 7.8 3.1l5.8-5.8C34.1 6.1 29.5 4 24 4A20 20 0 0 0 5.9 15l6.9 5.3c1.6-4.7 6-8.2 11.2-8.2Z"/></svg>}{isLoading ? "Connecting to Google..." : "Continue with Google"}</span></Button>
                <div className="flex items-center gap-3 text-xs text-[#6B778C]"><div className="h-px flex-1 bg-[#DFE1E6]" /><span>or continue with email</span><div className="h-px flex-1 bg-[#DFE1E6]" /></div>
              </div>
            )}
            {/* Error Message */}
            {error && (
              <div
                role="alert"
                className="mb-4 flex items-start gap-3 rounded-md bg-red-50 p-3 text-xs leading-relaxed text-red-700 sm:text-sm"
              >
                <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
                <span className="break-words">{error}</span>
              </div>
            )}

            {/* Success Message */}
            {success && (
              <div
                role="status"
                className="mb-4 rounded-md bg-green-50 p-3 text-xs leading-relaxed text-green-700 sm:text-sm"
              >
                {success}
              </div>
            )}

            {/* Forgot Password Form */}
            {showForgotPassword ? (
              <form onSubmit={handleForgotPassword} className="space-y-4">
                <div className="space-y-2">
                  <label
                    htmlFor="forgot-email"
                    className="text-xs font-bold uppercase text-[#6B778C]"
                  >
                    Email address
                  </label>

                  <Input
                    id="forgot-email"
                    type="email"
                    name="email"
                    placeholder="name@company.com"
                    autoComplete="email"
                    required
                    value={formData.email}
                    onChange={handleChange}
                    className="h-10 w-full border-[#DFE1E6] focus-visible:ring-[#0052CC]"
                  />
                </div>

                <Button
                  type="submit"
                  disabled={isLoading}
                  className="w-full bg-[#0052CC] text-white hover:bg-[#0747A6]"
                >
                  {isLoading ? "Sending..." : "Send Reset Link"}
                  {!isLoading && <ArrowRight className="ml-2 h-4 w-4" />}
                </Button>

                <button
                  type="button"
                  onClick={() => {
                    setShowForgotPassword(false);
                    setError("");
                    setSuccess("");
                  }}
                  className="w-full py-2 text-sm font-semibold text-[#0052CC] hover:underline"
                >
                  Back to Login
                </button>
              </form>
            ) : (
              /* Login and Signup Form */
              <form onSubmit={handleSubmit} className="space-y-4">
                {isSignUp && (
                  <div className="space-y-2">
                    <label
                      htmlFor="signup-name"
                      className="text-xs font-bold uppercase text-[#6B778C]"
                    >
                      Full name
                    </label>

                    <Input
                      id="signup-name"
                      type="text"
                      name="name"
                      placeholder="John Doe"
                      autoComplete="name"
                      required
                      value={formData.name}
                      onChange={handleChange}
                      className="h-10 w-full border-[#DFE1E6] focus-visible:ring-[#0052CC]"
                    />
                  </div>
                )}

                <div className="space-y-2">
                  <label
                    htmlFor="login-email"
                    className="text-xs font-bold uppercase text-[#6B778C]"
                  >
                    Email address
                  </label>

                  <Input
                    id="login-email"
                    type="email"
                    name="email"
                    placeholder="name@company.com"
                    autoComplete="email"
                    required
                    value={formData.email}
                    onChange={handleChange}
                    className="h-10 w-full border-[#DFE1E6] focus-visible:ring-[#0052CC]"
                  />
                </div>

                <div className="space-y-2">
                  <label
                    htmlFor="login-password"
                    className="text-xs font-bold uppercase text-[#6B778C]"
                  >
                    Password
                  </label>

                  <div className="relative">
                    <Input
                      id="login-password"
                      type={showPassword ? "text" : "password"}
                      name="password"
                      placeholder={
                        isSignUp ? "At least 6 characters" : "Your password"
                      }
                      autoComplete={
                        isSignUp ? "new-password" : "current-password"
                      }
                      required
                      minLength={isSignUp ? 6 : undefined}
                      value={formData.password}
                      onChange={handleChange}
                      className="h-10 w-full border-[#DFE1E6] pr-11 focus-visible:ring-[#0052CC]"
                    />

                    <button
                      type="button"
                      onClick={() => setShowPassword((prev) => !prev)}
                      aria-label={
                        showPassword ? "Hide password" : "Show password"
                      }
                      className="absolute right-3 top-1/2 -translate-y-1/2 text-[#6B778C] hover:text-[#0052CC]"
                    >
                      {showPassword ? (
                        <EyeOff className="h-5 w-5" />
                      ) : (
                        <Eye className="h-5 w-5" />
                      )}
                    </button>
                  </div>

                  {isSignUp && (
                    <p className="text-xs text-[#6B778C]">
                      Password must be at least 6 characters.
                    </p>
                  )}
                </div>

                {!isSignUp && (
                  <div className="flex justify-end">
                    <button
                      type="button"
                      onClick={() => {
                        setShowForgotPassword(true);
                        setError("");
                        setSuccess("");
                      }}
                      className="py-1 text-sm font-semibold text-[#0052CC] hover:underline"
                    >
                      Forgot Password?
                    </button>
                  </div>
                )}

                <Button
                  type="submit"
                  disabled={isLoading}
                  className="w-full bg-[#0052CC] text-white hover:bg-[#0747A6]"
                >
                  {isLoading
                    ? "Processing..."
                    : isReactivateAccount
                      ? "Reactivate Account"
                      : isSignUp
                        ? "Sign up"
                        : "Log in"}

                  {!isLoading && <ArrowRight className="ml-2 h-4 w-4" />}
                </Button>
              </form>
            )}

            {!showForgotPassword && !isSignUp && !isReactivateAccount && (
              <div className="mt-4 text-center text-xs sm:text-sm">
                <button type="button" onClick={() => { setIsReactivateAccount(true); setError(""); setSuccess(""); }} className="font-semibold text-[#0052CC] hover:underline">
                  Reactivate Account
                </button>
              </div>
            )}

            {/* Switch Login / Signup */}
            {!showForgotPassword && !isReactivateAccount && (
              <div className="mt-5 text-center text-xs leading-relaxed text-[#6B778C] sm:mt-6 sm:text-sm">
                {isSignUp
                  ? "Already have an account? "
                  : "Don't have an account? "}

                <button
                  type="button"
                  onClick={() => {
                    setIsSignUp(!isSignUp);
                    setShowPassword(false);
                    setError("");
                    setSuccess("");
                    setFormData({
                      name: "",
                      email: "",
                      password: "",
                    });
                  }}
                  className="font-semibold text-[#0052CC] hover:underline"
                >
                  {isSignUp ? "Log in" : "Sign up"}
                </button>
              </div>
            )}
            {isReactivateAccount && (
              <div className="mt-5 text-center text-xs sm:text-sm">
                <button type="button" onClick={() => { setIsReactivateAccount(false); setError(""); setSuccess(""); }} className="font-semibold text-[#0052CC] hover:underline">
                  Back to Login
                </button>
              </div>
            )}
          </CardContent>
        </Card>

        {/* Footer */}
        <div className="flex flex-wrap justify-center gap-x-6 gap-y-2 text-xs text-[#6B778C]">
          <span>Privacy Policy</span>
          <span>User Agreement</span>
        </div>
      </div>
    </main>
    </>
  );
};

export default Page;

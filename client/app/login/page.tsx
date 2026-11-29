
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

  const [isSignUp, setIsSignUp] = useState(false);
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

  const { login } = useAuth();

  useEffect(() => {
    if (typeof window !== "undefined") {
      const params = new URLSearchParams(window.location.search);
      if (params.get("expired") === "true") {
        setError("Your session has expired. Please sign in to continue.");
      }
    }
  }, []);

  const handleChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    const { name, value } = e.target;

    setFormData((prev) => ({
      ...prev,
      [name]: value,
    }));

    setError("");
    setSuccess("");
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();

    setIsLoading(true);
    setError("");
    setSuccess("");

    try {
      if (isSignUp) {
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

  const handleForgotPassword = async (e: React.FormEvent) => {
    e.preventDefault();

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
    <div className="flex min-h-screen items-center justify-center bg-[#F4F5F7] p-4">
      <div className="w-full max-w-md space-y-8">
        <div className="flex flex-col items-center gap-4 text-center">
          <div className="flex h-12 w-12 items-center justify-center rounded bg-[#0052CC] text-white">
            <FolderKanban className="h-8 w-8" />
          </div>

          <h1 className="text-2xl font-bold tracking-tight text-[#172B4D]">
            {showForgotPassword
              ? "Reset your password"
              : isSignUp
              ? "Create your account"
              : "Log in to your account"}
          </h1>
        </div>

        <Card className="border-none shadow-xl">
          <CardHeader>
            <CardTitle className="text-lg">
              {showForgotPassword
                ? "Forgot Password"
                : isSignUp
                ? "Get started"
                : "Welcome back"}
            </CardTitle>

            <CardDescription>
              {showForgotPassword
                ? "Enter your registered email address to request a password reset."
                : isSignUp
                ? "Create an account to start managing your projects"
                : "Enter your credentials to access your Jira projects"}
            </CardDescription>
          </CardHeader>

          <CardContent>
            {error && (
              <div className="mb-4 flex gap-3 rounded-md bg-red-50 p-3 text-sm text-red-700">
                <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
                <span>{error}</span>
              </div>
            )}

            {success && (
              <div className="mb-4 rounded-md bg-green-50 p-3 text-sm text-green-700">
                {success}
              </div>
            )}

            {showForgotPassword ? (
              <form
                onSubmit={handleForgotPassword}
                className="space-y-4"
              >
                <div className="space-y-2">
                  <label className="text-xs font-bold uppercase text-[#6B778C]">
                    Email address
                  </label>

                  <Input
                    type="email"
                    name="email"
                    placeholder="name@company.com"
                    required
                    value={formData.email}
                    onChange={handleChange}
                    className="h-10 border-[#DFE1E6] focus-visible:ring-[#0052CC]"
                  />
                </div>

                <Button
                  type="submit"
                  disabled={isLoading}
                  className="w-full bg-[#0052CC] text-white hover:bg-[#0747A6]"
                >
                  {isLoading ? "Sending..." : "Send Reset Link"}
                  {!isLoading && (
                    <ArrowRight className="ml-2 h-4 w-4" />
                  )}
                </Button>

                <button
                  type="button"
                  onClick={() => {
                    setShowForgotPassword(false);
                    setError("");
                    setSuccess("");
                  }}
                  className="w-full text-sm font-semibold text-[#0052CC] hover:underline"
                >
                  Back to Login
                </button>
              </form>
            ) : (
              <form onSubmit={handleSubmit} className="space-y-4">
                {isSignUp && (
                  <div className="space-y-2">
                    <label className="text-xs font-bold uppercase text-[#6B778C]">
                      Full name
                    </label>

                    <Input
                      type="text"
                      name="name"
                      placeholder="John Doe"
                      required
                      value={formData.name}
                      onChange={handleChange}
                      className="h-10 border-[#DFE1E6] focus-visible:ring-[#0052CC]"
                    />
                  </div>
                )}

                <div className="space-y-2">
                  <label className="text-xs font-bold uppercase text-[#6B778C]">
                    Email address
                  </label>

                  <Input
                    type="email"
                    name="email"
                    placeholder="name@company.com"
                    required
                    value={formData.email}
                    onChange={handleChange}
                    className="h-10 border-[#DFE1E6] focus-visible:ring-[#0052CC]"
                  />
                </div>

                <div className="space-y-2">
                  <label className="text-xs font-bold uppercase text-[#6B778C]">
                    Password
                  </label>

                  <div className="relative">
                    <Input
                      type={showPassword ? "text" : "password"}
                      name="password"
                      placeholder={
                        isSignUp
                          ? "At least 6 characters"
                          : "Your password"
                      }
                      required
                      minLength={isSignUp ? 6 : undefined}
                      value={formData.password}
                      onChange={handleChange}
                      className="h-10 border-[#DFE1E6] pr-11 focus-visible:ring-[#0052CC]"
                    />

                    <button
                      type="button"
                      onClick={() =>
                        setShowPassword((prev) => !prev)
                      }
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
                      Password must be at least 6 characters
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
                      className="text-sm font-semibold text-[#0052CC] hover:underline"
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
                    : isSignUp
                    ? "Sign up"
                    : "Log in"}

                  {!isLoading && (
                    <ArrowRight className="ml-2 h-4 w-4" />
                  )}
                </Button>
              </form>
            )}

            {!showForgotPassword && (
              <div className="mt-6 text-center text-sm text-[#6B778C]">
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
          </CardContent>
        </Card>

        <div className="flex justify-center gap-6 text-xs text-[#6B778C]">
          <span>Privacy Policy</span>
          <span>User Agreement</span>
        </div>
      </div>
    </div>
  );
};

export default Page;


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
import { AlertCircle, ArrowRight, FolderKanban } from "lucide-react";
import { useRouter } from "next/navigation";
import React, { useEffect, useState } from "react";

const Page = () => {
  const router = useRouter();
  const { user } = useAuth();

  const [formData, setFormData] = useState({
    name: "",
    key: "",
  });

  const [isLoading, setIsLoading] = useState(false);
  const [error, setError] = useState("");

  useEffect(() => {
    if (user === null) {
      router.replace("/login");
    }
  }, [user, router]);

  const handleChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    const { name, value } = e.target;

    setFormData((prevData) => ({
      ...prevData,
      [name]: name === "key" ? value.toUpperCase().replace(/[^A-Z]/g, "") : value,
    }));

    setError("");
  };

  const handleSubmit = async (e: React.FormEvent<HTMLFormElement>) => {
    e.preventDefault();

    if (!formData.name.trim()) {
      setError("Project name is required");
      return;
    }

    if (!formData.key.trim()) {
      setError("Project key is required");
      return;
    }

    if (!/^[A-Z]{1,5}$/.test(formData.key)) {
      setError("Project key must contain 1 to 5 letters only.");
      return;
    }

    if (!user?.id) {
      setError("User information is not available. Please log in again.");
      return;
    }

    setIsLoading(true);
    setError("");

    try {
      await axiosInstance.post("/api/projects", {
        name: formData.name.trim(),
        key: formData.key,
        ownerId: user.id,
      });

      router.push("/");
    } catch (err: any) {
      setError(
        err.response?.data?.message ||
          "Failed to create project. Please try again."
      );
    } finally {
      setIsLoading(false);
    }
  };

  const handleSkip = () => {
    router.push("/");
  };

  if (user === null || !user) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-[#F4F5F7]">
        <div className="h-8 w-8 animate-spin rounded-full border-2 border-[#0052CC] border-t-transparent" />
      </div>
    );
  }

  return (
    <main className="flex min-h-screen items-center justify-center bg-[#F4F5F7] px-3 py-8 sm:px-6 sm:py-10">
      <div className="w-full max-w-md space-y-6 sm:space-y-8">
        <div className="flex flex-col items-center gap-3 text-center sm:gap-4">
          <div className="flex h-12 w-12 items-center justify-center rounded-xl bg-[#0052CC] text-white shadow-md sm:h-14 sm:w-14">
            <FolderKanban className="h-6 w-6 sm:h-8 sm:w-8" />
          </div>

          <div className="space-y-1">
            <h1 className="text-xl font-bold tracking-tight text-[#172B4D] sm:text-2xl">
              Create your first project
            </h1>

            <p className="text-xs text-[#6B778C] sm:text-sm">
              Welcome, {user.name}!
            </p>
          </div>
        </div>

        <Card className="border-none shadow-lg sm:shadow-xl">
          <CardHeader className="space-y-1 p-4 sm:p-6">
            <CardTitle className="text-base text-[#172B4D] sm:text-lg">
              Set up your project
            </CardTitle>

            <CardDescription className="text-xs leading-relaxed sm:text-sm">
              Give your project a name and key to get started.
            </CardDescription>
          </CardHeader>

          <CardContent className="px-4 pb-5 sm:px-6 sm:pb-6">
            <form onSubmit={handleSubmit} className="space-y-5">
              {error && (
                <div
                  role="alert"
                  className="flex items-start gap-2.5 rounded-md border border-red-200 bg-red-50 p-3 text-xs leading-relaxed text-red-700 sm:text-sm"
                >
                  <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
                  <span className="break-words">{error}</span>
                </div>
              )}

              <div className="space-y-2">
                <label
                  htmlFor="project-name"
                  className="block text-xs font-bold uppercase tracking-wide text-[#6B778C]"
                >
                  Project name
                </label>

                <Input
                  id="project-name"
                  type="text"
                  name="name"
                  placeholder="e.g., Platform Services"
                  required
                  maxLength={100}
                  className="h-10 border-[#DFE1E6] text-sm focus-visible:ring-[#0052CC]"
                  value={formData.name}
                  onChange={handleChange}
                />

                <p className="text-xs leading-relaxed text-[#6B778C]">
                  This is the display name for your project.
                </p>
              </div>

              <div className="space-y-2">
                <label
                  htmlFor="project-key"
                  className="block text-xs font-bold uppercase tracking-wide text-[#6B778C]"
                >
                  Project key
                </label>

                <Input
                  id="project-key"
                  type="text"
                  name="key"
                  placeholder="e.g., PS"
                  maxLength={5}
                  required
                  className="h-10 border-[#DFE1E6] text-sm uppercase focus-visible:ring-[#0052CC]"
                  value={formData.key}
                  onChange={handleChange}
                />

                <p className="text-xs leading-relaxed text-[#6B778C]">
                  Used for issue keys (e.g., {formData.key || "PS"}-1).
                  Letters only, maximum 5 characters.
                </p>
              </div>

              <div className="space-y-3 pt-2">
                <Button
                  type="submit"
                  disabled={isLoading}
                  className="h-10 w-full bg-[#0052CC] text-sm text-white hover:bg-[#0747A6]"
                >
                  {isLoading ? "Creating project..." : "Create project"}

                  {!isLoading && (
                    <ArrowRight className="ml-2 h-4 w-4" />
                  )}
                </Button>

                <Button
                  type="button"
                  variant="outline"
                  onClick={handleSkip}
                  disabled={isLoading}
                  className="h-10 w-full bg-transparent text-sm"
                >
                  Skip for now
                </Button>
              </div>
            </form>
          </CardContent>
        </Card>

        <div className="rounded-lg border border-blue-200 bg-blue-50 p-3 sm:p-4">
          <p className="text-xs leading-relaxed text-blue-700 sm:text-sm">
            You can create additional projects anytime from the Projects page
            after you get started.
          </p>
        </div>
      </div>
    </main>
  );
};

export default Page;

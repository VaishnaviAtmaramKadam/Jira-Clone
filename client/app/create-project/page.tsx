
"use client";

import React, { useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { ArrowRight, AlertCircle, FolderKanban } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import axiosInstance from "@/lib/Axiosinstance";
import { useAuth } from "@/lib/AuthContext";

export default function Page() {
  const router = useRouter();
  const { user } = useAuth();

  const [projectData, setProjectData] = useState({ name: "", key: "" });
  const [error, setError] = useState("");
  const [isLoading, setIsLoading] = useState(false);

  useEffect(() => {
    if (user === null) {
      router.replace("/login");
    }
  }, [user, router]);

  const handleInputChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    const { name } = e.target;
    let { value } = e.target;

    if (name === "key") {
      value = value.toUpperCase().replace(/[^A-Z]/g, "");
    }

    setProjectData((prev) => ({ ...prev, [name]: value }));
    setError("");
  };

  const handleCreateProject = async (e: React.FormEvent<HTMLFormElement>) => {
    e.preventDefault();

    if (isLoading) return;

    if (!projectData.name.trim()) {
      setError("Project name is required");
      return;
    }

    if (!projectData.key.trim()) {
      setError("Project key is required");
      return;
    }

    if (projectData.key.length > 5) {
      setError("Project key must be 5 characters or less");
      return;
    }

    if (!user) {
      router.replace("/login");
      return;
    }

    setIsLoading(true);
    setError("");

    try {
      await axiosInstance.post("/api/projects", {
        name: projectData.name.trim(),
        key: projectData.key,
        ownerId: user.id,
      });

      router.push("/");
    } catch {
      setError("Failed to create project. Please try again.");
    } finally {
      setIsLoading(false);
    }
  };

  if (!user) {
    return (
      <div className="flex min-h-[50vh] items-center justify-center p-4">
        <p className="text-sm text-[#6B778C]">Checking authentication...</p>
      </div>
    );
  }

  return (
    <main className="min-h-full overflow-y-auto bg-[#F4F5F7] p-3 sm:p-6 lg:p-8">
      <div className="mx-auto w-full max-w-3xl">
        <div className="mb-5 flex items-start gap-3 sm:mb-8">
          <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-lg bg-[#0052CC] text-white sm:h-12 sm:w-12">
            <FolderKanban className="h-5 w-5 sm:h-6 sm:w-6" />
          </div>

          <div className="min-w-0">
            <h1 className="text-xl font-bold text-[#172B4D] sm:text-2xl lg:text-3xl">
              Create a new project
            </h1>
            <p className="mt-1 text-xs leading-relaxed text-[#5E6C84] sm:text-sm">
              Set up a new project to start managing your work.
            </p>
          </div>
        </div>

        <Card className="w-full border shadow-sm sm:shadow-md">
          <CardHeader className="space-y-1 p-4 sm:p-6">
            <CardTitle className="text-base sm:text-lg">
              Project details
            </CardTitle>
            <CardDescription className="text-xs sm:text-sm">
              Provide basic information about your project.
            </CardDescription>
          </CardHeader>

          <CardContent className="p-4 pt-0 sm:p-6 sm:pt-0">
            <form onSubmit={handleCreateProject} className="space-y-5">
              {error && (
                <div
                  role="alert"
                  className="flex items-start gap-3 rounded-md bg-red-50 p-3 text-sm text-red-700"
                >
                  <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
                  <span className="break-words">{error}</span>
                </div>
              )}

              <div className="space-y-2">
                <label
                  htmlFor="project-name"
                  className="text-xs font-bold uppercase text-[#6B778C]"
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
                  className="h-10 w-full border-[#DFE1E6] focus-visible:ring-[#0052CC]"
                  value={projectData.name}
                  onChange={handleInputChange}
                />
              </div>

              <div className="space-y-2">
                <label
                  htmlFor="project-key"
                  className="text-xs font-bold uppercase text-[#6B778C]"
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
                  autoCapitalize="characters"
                  className="h-10 w-full border-[#DFE1E6] focus-visible:ring-[#0052CC]"
                  value={projectData.key}
                  onChange={handleInputChange}
                />

                <p className="text-xs leading-relaxed text-[#6B778C]">
                  Used for issue keys (e.g., {projectData.key || "PS"}-1).
                  Letters only, maximum 5 characters.
                </p>
              </div>

              <div className="flex flex-col gap-3 border-t border-[#DFE1E6] pt-4 sm:flex-row sm:justify-end">
                <Button
                  type="button"
                  variant="outline"
                  onClick={() => router.back()}
                  disabled={isLoading}
                  className="w-full sm:w-auto sm:min-w-28"
                >
                  Cancel
                </Button>

                <Button
                  type="submit"
                  disabled={isLoading}
                  className="w-full bg-[#0052CC] text-white hover:bg-[#0747A6] sm:w-auto sm:min-w-40"
                >
                  {isLoading ? "Creating..." : "Create project"}
                  {!isLoading && <ArrowRight className="ml-2 h-4 w-4" />}
                </Button>
              </div>
            </form>
          </CardContent>
        </Card>
      </div>
    </main>
  );
}

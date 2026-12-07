
"use client";

import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import type { Project } from "@/lib/AuthContext";
import { useAuth } from "@/lib/AuthContext";
import axiosInstance from "@/lib/Axiosinstance";
import { Plus, Users } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import React, { useEffect, useState } from "react";

const Page = () => {
  const router = useRouter();
  const { user, setSelectedProject } = useAuth();

  const [project, setProject] = useState<Project[]>([]);
  const [issuesbyproject, setissuesbyproject] = useState<any>({});
  const [loading, setloading] = useState(false);

  const fetchproject = async () => {
    try {
      setloading(true);
      const res = await axiosInstance.get("/api/projects");
      setProject(Array.isArray(res.data) ? res.data : []);
    } catch (error) {
      console.error(error);
    } finally {
      setloading(false);
    }
  };

  const fetchissuesforproject = async (projectid: string) => {
    try {
      const res = await axiosInstance.get(
        `/api/issues/project/${projectid}`
      );

      setissuesbyproject((prev: any) => ({
        ...prev,
        [projectid]: res.data,
      }));
    } catch (error) {
      console.error(error);
    }
  };

  useEffect(() => {
    if (!user) return;
    fetchproject();
  }, [user]);

  useEffect(() => {
    project.forEach((project: any) => {
      fetchissuesforproject(project.id);
    });
  }, [project]);

  const redirectproject = () => {
    router.push("/create-project");
  };

  if (loading) {
    return (
      <div className="flex h-full min-h-[200px] items-center justify-center px-4 text-center text-sm text-[#6B778C]">
        Loading projects…
      </div>
    );
  }

  return (
    <div className="flex h-full min-h-0 min-w-0 flex-col overflow-y-auto p-3 sm:p-4 lg:p-6">
      {/* Page Header */}
      <div className="mb-4 sm:mb-6">
        <h1 className="mb-1 text-2xl font-bold text-[#172B4D] sm:text-3xl">
          Projects
        </h1>

        <p className="text-sm text-[#5E6C84] sm:text-base">
          Manage and view all your projects
        </p>
      </div>

      {/* Create Project */}
      <Button
        className="mb-5 w-full bg-[#0052CC] text-white hover:bg-[#0747A6] sm:mb-6 sm:w-fit"
        onClick={redirectproject}
      >
        <Plus className="mr-2 h-4 w-4" />
        Create Project
      </Button>

      {/* Project Cards */}
      {project.length > 0 && (
        <div className="grid min-w-0 grid-cols-1 gap-3 sm:grid-cols-2 sm:gap-4 xl:grid-cols-3">
          {project.map((project: any) => {
            const projectIssues = issuesbyproject[project.id] || [];
            const memberCount = project.memberIds?.length || 0;

            return (
              <Card
                key={project.id}
                className="min-w-0 cursor-pointer overflow-hidden transition-shadow hover:shadow-lg"
              >
                <CardHeader className="p-4 sm:p-6">
                  <div className="flex min-w-0 items-start justify-between gap-2">
                    <div className="min-w-0 flex-1">
                      <CardTitle className="break-words text-base text-[#172B4D] sm:text-lg">
                        {project.name}
                      </CardTitle>

                      <CardDescription className="mt-1 text-xs sm:text-sm">
                        Key: {project.key}
                      </CardDescription>
                    </div>

                    <Badge
                      variant="outline"
                      className="shrink-0 text-xs"
                    >
                      {project.key}
                    </Badge>
                  </div>
                </CardHeader>

                <CardContent className="p-4 pt-0 sm:p-6 sm:pt-0">
                  <div className="space-y-4">
                    <p className="min-h-[40px] break-words text-sm text-[#5E6C84]">
                      {project.description || "No description"}
                    </p>

                    <div className="flex flex-wrap items-center gap-x-4 gap-y-2 text-xs text-[#5E6C84] sm:text-sm">
                      <div className="flex items-center gap-2">
                        <Users className="h-4 w-4 shrink-0" />
                        <span>
                          {memberCount} members
                        </span>
                      </div>

                      <div className="flex items-center gap-2">
                        <span>
                          {projectIssues.length} issues
                        </span>
                      </div>
                    </div>

                    <Link
                      href="/"
                      className="block"
                      onClick={() => setSelectedProject(project)}
                    >
                      <Button
                        variant="outline"
                        className="mt-2 w-full border-[#0052CC] bg-transparent text-[#0052CC] hover:bg-[#DEEBFF]"
                      >
                        View Board
                      </Button>
                    </Link>
                  </div>
                </CardContent>
              </Card>
            );
          })}
        </div>
      )}

      {/* Empty State */}
      {project.length === 0 && (
        <div className="flex min-h-[250px] flex-1 flex-col items-center justify-center rounded-lg border border-dashed border-[#DFE1E6] px-4 py-10 text-center">
          <div className="mb-3 flex h-12 w-12 items-center justify-center rounded-full bg-[#DEEBFF]">
            <Users className="h-6 w-6 text-[#0052CC]" />
          </div>

          <p className="mb-2 font-semibold text-[#172B4D]">
            No projects yet
          </p>

          <p className="mb-4 text-sm text-[#5E6C84]">
            Create your first project to get started.
          </p>

          <Button
            className="bg-[#0052CC] text-white hover:bg-[#0747A6]"
            onClick={redirectproject}
          >
            <Plus className="mr-2 h-4 w-4" />
            Create your first project
          </Button>
        </div>
      )}
    </div>
  );
};

export default Page;

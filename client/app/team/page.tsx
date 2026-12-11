
"use client";

import React, { useCallback, useEffect, useState } from "react";

import {
  Avatar,
  AvatarFallback,
  AvatarImage,
} from "@/components/ui/avatar";

import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";

import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";

import { useAuth } from "@/lib/AuthContext";
import axiosInstance from "@/lib/Axiosinstance";

import { Mail, Trash2, UserPlus } from "lucide-react";

interface TeamMember {
  id?: string;
  _id?: string;
  name?: string;
  email?: string;
  role?: string;
  group?: string;
  avatar?: string;
}

interface Project {
  id: string;
  name: string;
  description?: string;
  memberIds?: string[];
  members?: TeamMember[];
  [key: string]: any;
}

const Page = () => {
  const { selectedProject, setSelectedProject } = useAuth();

  const [teamMembers, setTeamMembers] = useState<TeamMember[]>([]);
  const [selectedGroup, setSelectedGroup] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const [projectLoading, setProjectLoading] = useState(true);
  const [error, setError] = useState("");
  const [addMemberOpen, setAddMemberOpen] = useState(false);
  const [memberMode, setMemberMode] = useState<"new" | "existing">("new");
  const [memberNameInput, setMemberNameInput] = useState("");
  const [memberEmailInput, setMemberEmailInput] = useState("");
  const [memberPasswordInput, setMemberPasswordInput] = useState("");
  const [memberGroupInput, setMemberGroupInput] = useState("Engineering");
  const [addMemberError, setAddMemberError] = useState("");

  const fetchProjectDetails = useCallback(
    async (projectId: string): Promise<Project> => {
      const response = await axiosInstance.get(
        `/api/projects/${projectId}`
      );

      return response.data;
    },
    []
  );

  useEffect(() => {
    let cancelled = false;

    const loadProject = async () => {
      if (selectedProject?.id) {
        setProjectLoading(false);
        return;
      }

      try {
        setProjectLoading(true);

        const response = await axiosInstance.get("/api/projects");

        const projects: Project[] = Array.isArray(response.data)
          ? response.data
          : [];

        if (!cancelled && projects.length > 0) {
          setSelectedProject(projects[0]);
        }
      } catch (err) {
        console.error("Project loading error:", err);

        if (!cancelled) {
          setError("Unable to load projects.");
        }
      } finally {
        if (!cancelled) {
          setProjectLoading(false);
        }
      }
    };

    loadProject();

    return () => {
      cancelled = true;
    };
  }, [selectedProject?.id, setSelectedProject]);

  const fetchMembers = useCallback(async () => {
    const projectId = selectedProject?.id;

    if (!projectId) {
      setTeamMembers([]);
      return;
    }

    try {
      setLoading(true);
      setError("");

      const project = await fetchProjectDetails(String(projectId));

      if (Array.isArray(project.members)) {
        setTeamMembers(project.members);
        return;
      }

      const memberIds = Array.isArray(project.memberIds)
        ? project.memberIds
            .map((member: any) =>
              String(
                typeof member === "object"
                  ? member.id || member._id || ""
                  : member
              )
            )
            .filter(Boolean)
        : [];

      if (memberIds.length === 0) {
        setTeamMembers([]);
        return;
      }

      const users = await Promise.all(
        memberIds.map(async (id: string) => {
          try {
            const response = await axiosInstance.get(
              `/api/users/${id}`
            );

            return response.data;
          } catch (err) {
            console.error("Member fetch error:", err);
            return null;
          }
        })
      );

      setTeamMembers(users.filter(Boolean));
    } catch (err) {
      console.error("Fetch members error:", err);
      setError("Unable to load team members.");
      setTeamMembers([]);
    } finally {
      setLoading(false);
    }
  }, [selectedProject?.id, fetchProjectDetails]);

  useEffect(() => {
    if (selectedProject?.id) {
      fetchMembers();
    }
  }, [selectedProject?.id, fetchMembers]);

  const handleAddMember = () => {
    if (!selectedProject?.id) {
      alert("Please select a project first.");
      return;
    }
    setMemberMode("new");
    setMemberNameInput("");
    setMemberEmailInput("");
    setMemberPasswordInput("");
    setMemberGroupInput("Engineering");
    setAddMemberError("");
    setAddMemberOpen(true);
  };

  const handleSubmitMember = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const projectSelection = selectedProject;
    if (!projectSelection?.id) {
      setAddMemberError("Please select a project first.");
      return;
    }
    const name = memberNameInput.trim();
    const email = memberEmailInput.trim().toLowerCase();
    const password = memberPasswordInput;
    const emailRegex = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

    if (memberMode === "new" && !name) {
      setAddMemberError("Member name is required.");
      return;
    }
    if (!emailRegex.test(email)) {
      setAddMemberError("Please enter a valid email address.");
      return;
    }
    if (
      memberMode === "new" &&
      (password.length < 8 ||
      !/[A-Z]/.test(password) ||
      !/[a-z]/.test(password) ||
      !/[0-9]/.test(password) ||
      !/[^A-Za-z0-9]/.test(password))
    ) {
      setAddMemberError("Password must be at least 8 characters and include uppercase, lowercase, number and special character.");
      return;
    }

    try {
      setLoading(true);
      setError("");
      setAddMemberError("");

      if (memberMode === "existing") {
        await axiosInstance.post(
          `/api/projects/${projectSelection.id}/members`,
          {
            email,
            group: memberGroupInput,
            role: "MEMBER",
          }
        );
        await fetchMembers();
        setAddMemberOpen(false);
        alert("Existing member added successfully!");
        return;
      }

      const response = await axiosInstance.post("/api/users/signup", {
        name,
        email,
        password,
        role: "USER",
        group: memberGroupInput,
        avatar: `https://i.pravatar.cc/150?u=${encodeURIComponent(email)}`,
      });

      const newUserId = response.data?.id;
      if (!newUserId) {
        throw new Error("User ID was not returned by signup API.");
      }

      const project = await fetchProjectDetails(String(projectSelection.id));
      const existingIds = Array.isArray(project.memberIds)
        ? project.memberIds.map((id: any) =>
            String(typeof id === "object" ? id.id || id._id : id)
          )
        : [];
      const updatedIds = Array.from(new Set([...existingIds, String(newUserId)]));

      await axiosInstance.put(`/api/projects/${projectSelection.id}`, {
        name: project.name || projectSelection.name,
        description: project.description || projectSelection.description || "",
        memberIds: updatedIds,
      });

      await fetchMembers();
      setAddMemberOpen(false);
      alert("Member added successfully!");
    } catch (err: any) {
      console.error("Add member error:", err);
      setAddMemberError(
        err?.response?.data?.message ||
          err?.response?.data ||
          err?.message ||
          "Unable to add member."
      );
    } finally {
      setLoading(false);
    }
  };

  const handleDeleteMember = async (
    userId: string,
    memberName: string
  ) => {
    if (!selectedProject?.id || !userId) {
      return;
    }

    if (!confirm(`Remove ${memberName} from this project?`)) {
      return;
    }

    try {
      setLoading(true);
      setError("");

      const project = await fetchProjectDetails(
        String(selectedProject.id)
      );

      const currentIds = Array.isArray(project.memberIds)
        ? project.memberIds.map((id: any) =>
            String(
              typeof id === "object"
                ? id.id || id._id
                : id
            )
          )
        : [];

      const updatedIds = currentIds.filter(
        (id: string) => id !== String(userId)
      );

      await axiosInstance.put(
        `/api/projects/${selectedProject.id}`,
        {
          name: project.name || selectedProject.name,
          description:
            project.description ||
            selectedProject.description ||
            "",
          memberIds: updatedIds,
        }
      );

      await fetchMembers();

      alert("Member removed successfully!");
    } catch (err: any) {
      console.error("Delete member error:", err);

      alert(
        err?.response?.data?.message ||
          "Unable to remove member."
      );
    } finally {
      setLoading(false);
    }
  };

  const groups = Array.from(
    new Set(
      teamMembers.map(
        (member) => member.group || "Unassigned"
      )
    )
  );

  const filteredMembers = selectedGroup
    ? teamMembers.filter(
        (member) =>
          (member.group || "Unassigned") === selectedGroup
      )
    : teamMembers;

  if (projectLoading) {
    return (
      <div className="flex h-full min-h-[200px] items-center justify-center px-4 text-center text-sm text-[#6B778C]">
        Loading project...
      </div>
    );
  }

  return (
    <div className="relative flex h-full min-h-0 min-w-0 flex-col overflow-y-auto bg-[#F4F5F7] p-3 sm:p-4 lg:p-6">
      {loading && (
        <div className="absolute inset-0 z-50 flex items-center justify-center bg-white/70">
          <p className="rounded-md bg-white px-4 py-3 text-sm text-[#6B778C] shadow">
            Updating team...
          </p>
        </div>
      )}

      {/* Header */}
      <header className="mb-5 flex flex-col gap-3 sm:mb-8 sm:flex-row sm:items-center sm:justify-between">
        <div className="min-w-0">
          <h1 className="text-2xl font-bold text-[#172B4D] sm:text-3xl">
            Team Management
          </h1>

          <p className="mt-1 text-sm text-[#5E6C84]">
            {teamMembers.length} team members
          </p>
        </div>

        <Button
          className="w-full bg-[#0052CC] text-white hover:bg-[#0747A6] sm:w-auto"
          onClick={handleAddMember}
          disabled={loading || !selectedProject?.id}
        >
          <UserPlus className="mr-2 h-4 w-4" />
          Add Member
        </Button>
      </header>

      {addMemberOpen && (
        <div className="fixed inset-0 z-[60] flex items-center justify-center bg-black/50 p-4">
          <form onSubmit={handleSubmitMember} className="w-full max-w-lg space-y-4 rounded-xl bg-white p-5 shadow-xl sm:p-6">
            <div>
              <h2 className="text-xl font-semibold text-[#172B4D]">Add Team Member</h2>
              <p className="mt-1 text-sm text-[#6B778C]">Choose whether to create a new account or add an existing user.</p>
            </div>
            <div className="grid grid-cols-2 gap-2 rounded-md bg-[#F4F5F7] p-1">
              <button type="button" onClick={() => { setMemberMode("new"); setAddMemberError(""); }} className={`rounded-md px-3 py-2 text-sm font-medium ${memberMode === "new" ? "bg-white text-[#0052CC] shadow-sm" : "text-[#5E6C84]"}`}>New User</button>
              <button type="button" onClick={() => { setMemberMode("existing"); setAddMemberError(""); }} className={`rounded-md px-3 py-2 text-sm font-medium ${memberMode === "existing" ? "bg-white text-[#0052CC] shadow-sm" : "text-[#5E6C84]"}`}>Existing User</button>
            </div>
            {addMemberError && (
              <div className="rounded-md border border-red-200 bg-red-50 px-3 py-2 text-sm text-red-700">{String(addMemberError)}</div>
            )}
            {memberMode === "new" && (
              <div className="space-y-1.5">
                <label htmlFor="team-member-name" className="text-sm font-medium text-[#172B4D]">Full Name</label>
                <input id="team-member-name" value={memberNameInput} onChange={(event) => setMemberNameInput(event.target.value)} placeholder="Enter member name" className="h-10 w-full rounded-md border border-[#DFE1E6] px-3 text-sm outline-none focus:border-[#0052CC]" required />
              </div>
            )}
            <div className="space-y-1.5">
              <label htmlFor="team-member-email" className="text-sm font-medium text-[#172B4D]">Email Address</label>
              <input id="team-member-email" type="email" value={memberEmailInput} onChange={(event) => setMemberEmailInput(event.target.value)} placeholder="Enter member email" className="h-10 w-full rounded-md border border-[#DFE1E6] px-3 text-sm outline-none focus:border-[#0052CC]" required />
            </div>
            {memberMode === "new" && (
              <div className="space-y-1.5">
                <label htmlFor="team-member-password" className="text-sm font-medium text-[#172B4D]">Temporary Password</label>
                <input id="team-member-password" type="password" value={memberPasswordInput} onChange={(event) => setMemberPasswordInput(event.target.value)} placeholder="Minimum 8 characters" className="h-10 w-full rounded-md border border-[#DFE1E6] px-3 text-sm outline-none focus:border-[#0052CC]" required />
                <p className="text-xs text-[#6B778C]">Include uppercase, lowercase, number and special character.</p>
              </div>
            )}
            <div className="grid gap-4 sm:grid-cols-2">
              <div className="space-y-1.5">
                <label className="text-sm font-medium text-[#172B4D]">Role</label>
                <div className="flex h-10 items-center rounded-md border border-[#DFE1E6] bg-[#F4F5F7] px-3 text-sm text-[#42526E]">{memberMode === "existing" ? "Existing account role is kept" : "USER"}</div>
              </div>
              <div className="space-y-1.5">
                <label htmlFor="team-member-group" className="text-sm font-medium text-[#172B4D]">Group</label>
                <select id="team-member-group" value={memberGroupInput} onChange={(event) => setMemberGroupInput(event.target.value)} className="h-10 w-full rounded-md border border-[#DFE1E6] bg-white px-3 text-sm outline-none focus:border-[#0052CC]">
                  <option value="Engineering">Engineering</option>
                  <option value="Design">Design</option>
                  <option value="Admin">Admin</option>
                  <option value="Unassigned">Unassigned</option>
                </select>
              </div>
            </div>
            {memberMode === "existing" && <p className="text-xs text-[#6B778C]">The existing account role and other details will stay the same; the selected group will be assigned.</p>}
            <div className="flex flex-col-reverse gap-2 pt-2 sm:flex-row sm:justify-end">
              <Button type="button" variant="outline" className="w-full sm:w-auto" onClick={() => setAddMemberOpen(false)} disabled={loading}>Cancel</Button>
              <Button type="submit" className="w-full bg-[#0052CC] text-white hover:bg-[#0747A6] sm:w-auto" disabled={loading}>{loading ? "Adding..." : memberMode === "existing" ? "Add Existing User" : "Create & Add Member"}</Button>
            </div>
          </form>
        </div>
      )}

      {/* Error */}
      {error && (
        <div className="mb-4 flex flex-col gap-2 rounded-md border border-red-300 bg-white p-3 text-sm text-red-600 sm:flex-row sm:items-center sm:justify-between">
          <span className="break-words">{error}</span>

          <Button
            variant="outline"
            className="w-full sm:w-auto"
            onClick={fetchMembers}
            disabled={loading}
          >
            Retry
          </Button>
        </div>
      )}

      {!selectedProject ? (
        <div className="flex flex-1 items-center justify-center px-4 text-center text-sm text-[#5E6C84]">
          No project available. Please create a project first.
        </div>
      ) : (
        <>
          {/* Group Filter */}
          <div className="mb-5 flex flex-wrap gap-2 sm:mb-6">
            <Button
              size="sm"
              variant={selectedGroup === null ? "default" : "outline"}
              onClick={() => setSelectedGroup(null)}
              className={
                selectedGroup === null
                  ? "bg-[#0052CC] text-white"
                  : ""
              }
            >
              All Members
            </Button>

            {groups.map((group) => (
              <Button
                key={group}
                size="sm"
                variant={
                  selectedGroup === group ? "default" : "outline"
                }
                onClick={() => setSelectedGroup(group)}
                className={
                  selectedGroup === group
                    ? "bg-[#0052CC] text-white"
                    : ""
                }
              >
                {group}
              </Button>
            ))}
          </div>

          {/* Mobile Member Cards */}
          <div className="space-y-3 md:hidden">
            {filteredMembers.length > 0 ? (
              filteredMembers.map((member, index) => {
                const memberId = String(
                  member.id || member._id || ""
                );

                const memberName =
                  member.name || "Unknown User";

                return (
                  <div
                    key={memberId || index}
                    className="rounded-lg border bg-white p-4 shadow-sm"
                  >
                    <div className="flex min-w-0 items-start justify-between gap-3">
                      <div className="flex min-w-0 items-center gap-3">
                        <Avatar className="h-10 w-10 shrink-0">
                          <AvatarImage
                            src={member.avatar || ""}
                            alt={memberName}
                          />

                          <AvatarFallback>
                            {memberName.charAt(0).toUpperCase()}
                          </AvatarFallback>
                        </Avatar>

                        <div className="min-w-0">
                          <p className="break-words font-semibold text-[#172B4D]">
                            {memberName}
                          </p>

                          <div className="mt-1 flex min-w-0 items-center gap-1.5 text-xs text-[#5E6C84]">
                            <Mail className="h-3.5 w-3.5 shrink-0" />
                            <span className="break-all">
                              {member.email || "No email"}
                            </span>
                          </div>
                        </div>
                      </div>

                      <Button
                        variant="ghost"
                        size="icon"
                        className="h-9 w-9 shrink-0 text-red-500 hover:bg-red-50 hover:text-red-700"
                        onClick={() =>
                          handleDeleteMember(memberId, memberName)
                        }
                        disabled={loading || !memberId}
                        aria-label={`Remove ${memberName}`}
                      >
                        <Trash2 className="h-4 w-4" />
                      </Button>
                    </div>

                    <div className="mt-4 flex flex-wrap items-center gap-2 border-t pt-3">
                      <Badge
                        className={
                          member.role === "ADMIN"
                            ? "bg-red-100 text-red-800"
                            : "bg-blue-100 text-blue-800"
                        }
                      >
                        {member.role || "USER"}
                      </Badge>

                      <Badge
                        variant="outline"
                        className="bg-[#EBECF0]"
                      >
                        {member.group || "Unassigned"}
                      </Badge>
                    </div>
                  </div>
                );
              })
            ) : (
              <div className="rounded-lg border bg-white py-8 text-center text-sm text-[#6B778C]">
                {loading ? "Loading members..." : "No members found"}
              </div>
            )}
          </div>

          {/* Desktop and Tablet Table */}
          <div className="hidden min-w-0 flex-1 overflow-auto rounded-lg border bg-white md:block">
            <Table>
              <TableHeader className="sticky top-0 bg-[#F4F5F7]">
                <TableRow>
                  <TableHead>Name</TableHead>
                  <TableHead>Email</TableHead>
                  <TableHead>Role</TableHead>
                  <TableHead>Group</TableHead>
                  <TableHead>Action</TableHead>
                </TableRow>
              </TableHeader>

              <TableBody>
                {filteredMembers.length > 0 ? (
                  filteredMembers.map((member, index) => {
                    const memberId = String(
                      member.id || member._id || ""
                    );

                    const memberName =
                      member.name || "Unknown User";

                    return (
                      <TableRow key={memberId || index}>
                        <TableCell>
                          <div className="flex items-center gap-3">
                            <Avatar className="h-8 w-8">
                              <AvatarImage
                                src={member.avatar || ""}
                                alt={memberName}
                              />

                              <AvatarFallback>
                                {memberName.charAt(0).toUpperCase()}
                              </AvatarFallback>
                            </Avatar>

                            <span className="font-semibold">
                              {memberName}
                            </span>
                          </div>
                        </TableCell>

                        <TableCell>
                          <div className="flex items-center gap-2">
                            <Mail className="h-4 w-4 shrink-0" />
                            <span className="break-all">
                              {member.email || "No email"}
                            </span>
                          </div>
                        </TableCell>

                        <TableCell>
                          <Badge
                            className={
                              member.role === "ADMIN"
                                ? "bg-red-100 text-red-800"
                                : "bg-blue-100 text-blue-800"
                            }
                          >
                            {member.role || "USER"}
                          </Badge>
                        </TableCell>

                        <TableCell>
                          <Badge
                            variant="outline"
                            className="bg-[#EBECF0]"
                          >
                            {member.group || "Unassigned"}
                          </Badge>
                        </TableCell>

                        <TableCell>
                          <Button
                            variant="ghost"
                            size="icon"
                            className="text-red-500 hover:text-red-700"
                            onClick={() =>
                              handleDeleteMember(memberId, memberName)
                            }
                            disabled={loading || !memberId}
                            aria-label={`Remove ${memberName}`}
                          >
                            <Trash2 className="h-4 w-4" />
                          </Button>
                        </TableCell>
                      </TableRow>
                    );
                  })
                ) : (
                  <TableRow>
                    <TableCell
                      colSpan={5}
                      className="py-8 text-center text-[#6B778C]"
                    >
                      {loading ? "Loading members..." : "No members found"}
                    </TableCell>
                  </TableRow>
                )}
              </TableBody>
            </Table>
          </div>
        </>
      )}
    </div>
  );
};

export default Page;

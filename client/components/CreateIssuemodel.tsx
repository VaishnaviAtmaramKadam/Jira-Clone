"use client";

import React, { useEffect, useState } from "react";
import { Dialog, DialogContent, DialogHeader, DialogTitle } from "./ui/dialog";
import { AlertCircle } from "lucide-react";
import { Input } from "./ui/input";
import { Button } from "./ui/button";
import { Textarea } from "./ui/textarea";
import { useAuth } from "@/lib/AuthContext";
import axiosInstance from "@/lib/Axiosinstance";
import { parseTimeToMinutes, validateTimeInput } from "@/lib/timeUtils";

interface CreateIssueModalProps {
  isOpen: boolean;
  onClose: () => void;
  onIssueCreated?: () => void;
  defaultParentIssueId?: string;
  defaultType?: string;
}

const CreateIssuemodel: React.FC<CreateIssueModalProps> = ({
  isOpen,
  onClose,
  onIssueCreated,
  defaultParentIssueId,
  defaultType,
}) => {
  const { user, selectedProject } = useAuth();

  const [isloading, setIsloading] = useState(false);
  const [error, setError] = useState("");
  const [teamMembers, setTeamMembers] = useState<any[]>([]);
  const [parentCandidates, setParentCandidates] = useState<any[]>([]);
  const [formData, setFormData] = useState({
    title: "",
    description: "",
    type: defaultType || "TASK",
    priority: "MEDIUM",
    assigneeId: "",
    parentIssueId: defaultParentIssueId || "",
    originalEstimate: "",
    dueDate: "",
  });

  // Reset form when modal opens or defaults change
  useEffect(() => {
    if (isOpen) {
      setFormData({
        title: "",
        description: "",
        type: defaultType || "TASK",
        priority: "MEDIUM",
        assigneeId: "",
        parentIssueId: defaultParentIssueId || "",
        originalEstimate: "",
        dueDate: "",
      });
      setError("");
    }
  }, [isOpen, defaultParentIssueId, defaultType]);

  // Fetch project team members and candidate parent issues
  useEffect(() => {
    if (!selectedProject?.id || !isOpen) return;

    const fetchData = async () => {
      try {
        const [membersRes, issuesRes] = await Promise.all([
          axiosInstance.get(`/api/projects/${selectedProject.id}`),
          axiosInstance.get(`/api/issues/project/${selectedProject.id}`),
        ]);

        setTeamMembers(membersRes.data?.members || []);

        // Only standard issues (not subtasks) can be parents of a subtask
        const nonSubtasks = (issuesRes.data || []).filter(
          (i: any) => i.type !== "SUBTASK"
        );
        setParentCandidates(nonSubtasks);
      } catch (err) {
        console.error("Failed to load project details for create modal", err);
      }
    };

    fetchData();
  }, [selectedProject?.id, isOpen]);

  const handleChange = (
    e: React.ChangeEvent<
      HTMLInputElement | HTMLTextAreaElement | HTMLSelectElement
    >
  ) => {
    const { name, value } = e.target;
    setFormData((prevData) => ({
      ...prevData,
      [name]: value,
    }));
    setError("");
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();

    if (!user || !selectedProject) {
      setError("No project or user is currently selected.");
      return;
    }

    if (!formData.title.trim()) {
      setError("Issue title is required.");
      return;
    }

    if (formData.type === "SUBTASK" && !formData.parentIssueId) {
      setError("A subtask requires a parent task to be selected.");
      return;
    }

    if (formData.originalEstimate.trim()) {
      const check = validateTimeInput(formData.originalEstimate, {
        fieldName: "Original estimate",
        allowZero: true,
        required: false,
      });
      if (!check.isValid) {
        setError(check.errorMessage || "Original estimate cannot be negative.");
        return;
      }
    }

    try {
      setIsloading(true);
      setError("");

      const estimateMinutes = parseTimeToMinutes(formData.originalEstimate);

      const payload: any = {
        title: formData.title.trim(),
        description: formData.description.trim(),
        type: formData.type,
        priority: formData.priority,
        status: "TODO",
        projectId: selectedProject.id,
        reporterId: user.id,
        assigneeId: formData.assigneeId || null,
        order: 0,
        originalEstimateMinutes: estimateMinutes,
        remainingEstimateMinutes: estimateMinutes,
        timeSpentMinutes: 0,
        dueDate: formData.dueDate || null,
      };

      if (formData.type === "SUBTASK") {
        payload.parentIssueId = formData.parentIssueId;
      }

      await axiosInstance.post("/api/issues", payload);

      onIssueCreated?.();
      onClose();
    } catch (err: any) {
      console.error("Failed to create issue", err);
      const serverMsg =
        err.response?.data?.message ||
        err.response?.data?.error ||
        "Failed to create issue. Please check the inputs.";
      setError(serverMsg);
    } finally {
      setIsloading(false);
    }
  };

  return (
    <Dialog open={isOpen} onOpenChange={onClose}>
      <DialogContent className="max-w-2xl max-h-[90vh] overflow-y-auto">
        <DialogHeader>
          <DialogTitle>
            {formData.type === "SUBTASK" ? "Create Subtask" : "Create Issue"}
          </DialogTitle>
        </DialogHeader>

        <form onSubmit={handleSubmit} className="space-y-4">
          {error && (
            <div className="flex gap-3 rounded-md bg-red-50 p-3 text-sm text-red-700">
              <AlertCircle className="h-4 w-4 flex-shrink-0 mt-0.5" />
              <span>{error}</span>
            </div>
          )}

          
          <div className="space-y-2"> <label className="text-sm font-semibold text-[#172B4D]">
              Issue Title *
            </label>
            <Input
              type="text"
              name="title"
              placeholder="e.g., Implement user authentication"
              required
              className="h-10 border-[#DFE1E6] focus-visible:ring-[#0052CC]"
              value={formData.title}
              onChange={handleChange}
            />
          </div>

          <div className="space-y-2">
            <label className="text-sm font-semibold text-[#172B4D]">
              Description
            </label>
            <Textarea
              name="description"
              placeholder="Add a description (optional)"
              className="min-h-[100px] border-[#DFE1E6] focus-visible:ring-[#0052CC] resize-none"
              value={formData.description}
              onChange={handleChange}
            />
          </div>

          <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
            <div className="space-y-2">
              <label className="text-sm font-semibold text-[#172B4D]">
                Type
              </label>
              <select
                name="type"
                className="w-full h-10 rounded border border-[#DFE1E6] bg-white px-3 text-sm text-[#172B4D] focus-visible:ring-2 focus-visible:ring-[#0052CC]"
                value={formData.type}
                onChange={handleChange}
              >
                <option value="TASK">Task</option>
                <option value="BUG">Bug</option>
                <option value="STORY">Story</option>
                <option value="SUBTASK">Subtask</option>
              </select>
            </div>

            <div className="space-y-2">
              <label className="text-sm font-semibold text-[#172B4D]">
                Priority
              </label>
              <select
                name="priority"
                className="w-full h-10 rounded border border-[#DFE1E6] bg-white px-3 text-sm text-[#172B4D] focus-visible:ring-2 focus-visible:ring-[#0052CC]"
                value={formData.priority}
                onChange={handleChange}
              >
                <option value="LOW">Low</option>
                <option value="MEDIUM">Medium</option>
                <option value="HIGH">High</option>
              </select>
            </div>

            <div className="space-y-2">
              <label className="text-sm font-semibold text-[#172B4D]">
                Assignee
              </label>
              <select
                name="assigneeId"
                className="w-full h-10 rounded border border-[#DFE1E6] bg-white px-3 text-sm text-[#172B4D] focus-visible:ring-2 focus-visible:ring-[#0052CC]"
                value={formData.assigneeId || ""}
                onChange={handleChange}
              >
                <option value="">Unassigned</option>
                {teamMembers.map((member: any) => (
                  <option key={member.id} value={member.id}>
                    {member.name}
                  </option>
                ))}
              </select>
            </div>
          </div>

          <div className="space-y-2">
            <label className="text-sm font-semibold text-[#172B4D] flex items-center justify-between">
              <span>Original Estimate (optional)</span>
              <span className="text-xs font-normal text-[#5E6C84]">e.g. 2d, 4h, 30m</span>
            </label>
            <Input
              type="text"
              name="originalEstimate"
              placeholder="e.g., 4h"
              className="h-10 border-[#DFE1E6] focus-visible:ring-[#0052CC]"
              value={formData.originalEstimate}
              onChange={handleChange}
            />
          </div>

                    {/* Due Date */}
          <div className="space-y-2">
            <label className="text-sm font-semibold text-[#172B4D]">
              Due Date (optional)
            </label>
            <Input
              type="date"
              name="dueDate"
              className="h-10 border-[#DFE1E6] focus-visible:ring-[#0052CC]"
              value={formData.dueDate}
              onChange={handleChange}
            />
            <p className="text-xs text-[#5E6C84]">
              Set a deadline for completing this issue.
            </p>
          </div>
          
          {/* Parent Issue Selection (Shown when type is SUBTASK) */}
          {formData.type === "SUBTASK" && (
            <div className="space-y-2 rounded-md bg-[#F4F5F7] p-3 border border-[#DFE1E6]">
              <label className="text-sm font-semibold text-[#172B4D] flex items-center justify-between">
                <span>Parent Task *</span>
                <span className="text-xs font-normal text-[#5E6C84]">
                  Subtasks must belong to a parent task
                </span>
              </label>
              <select
                name="parentIssueId"
                required
                className="w-full h-10 rounded border border-[#DFE1E6] bg-white px-3 text-sm text-[#172B4D] focus-visible:ring-2 focus-visible:ring-[#0052CC]"
                value={formData.parentIssueId}
                onChange={handleChange}
              >
                <option value="">Select a parent task...</option>
                {parentCandidates.map((parent: any) => (
                  <option key={parent.id} value={parent.id}>
                    {parent.key ? `[${parent.key}] ` : ""}
                    {parent.title} ({parent.status})
                  </option>
                ))}
              </select>
              {parentCandidates.length === 0 && (
                <p className="text-xs text-amber-600">
                  No existing parent tasks found in this project. Please create a Task first.
                </p>
              )}
            </div>
          )}

          <div className="flex justify-end gap-2 pt-4 border-t">
            <Button
              type="button"
              variant="outline"
              onClick={onClose}
              disabled={isloading}
            >
              Cancel
            </Button>
            <Button
              type="submit"
              className="bg-[#0052CC] text-white hover:bg-[#0747A6]"
              disabled={isloading}
            >
              {isloading ? "Creating..." : "Create Issue"}
            </Button>
          </div>
        </form>
      </DialogContent>
    </Dialog>
  );
};

export default CreateIssuemodel;

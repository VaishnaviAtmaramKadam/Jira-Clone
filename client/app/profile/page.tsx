"use client";

import React, { useState, useEffect, useRef } from "react";
import { Avatar, AvatarFallback, AvatarImage } from "@/components/ui/avatar";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { useRouter } from "next/navigation";
import { useAuth } from "@/lib/AuthContext";
import axiosInstance from "@/lib/Axiosinstance";
import { getAvatarUrl } from "@/lib/utils";
import {
  AlertCircle,
  AlertTriangle,
  Camera,
  CheckCircle2,
  Eye,
  EyeOff,
  FileImage,
  Key,
  Lock,
  Mail,
  RefreshCw,
  Save,
  Send,
  ShieldCheck,
  Trash2,
  Upload,
  User as UserIcon,
  X,
} from "lucide-react";

const AVATAR_PRESETS = [
  "https://images.unsplash.com/photo-1534528741775-53994a69daeb?w=150&auto=format&fit=crop&q=80",
  "https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d?w=150&auto=format&fit=crop&q=80",
  "https://images.unsplash.com/photo-1494790108377-be9c29b29330?w=150&auto=format&fit=crop&q=80",
  "https://images.unsplash.com/photo-1500648767791-00dcc994a43e?w=150&auto=format&fit=crop&q=80",
  "https://api.dicebear.com/7.x/bottts/svg?seed=jira1",
  "https://api.dicebear.com/7.x/bottts/svg?seed=jira2",
];

const ALLOWED_IMAGE_TYPES = [
  "image/jpeg",
  "image/jpg",
  "image/png",
  "image/webp",
];
const MAX_FILE_SIZE_BYTES = 5 * 1024 * 1024; // 5 MB

const ProfilePage = () => {
  const router = useRouter();
  const { user, updateUser, logout } = useAuth();

  // Profile Form State
  const [name, setName] = useState("");
  const [email, setEmail] = useState("");
  const [group, setGroup] = useState("");
  const [profileSaving, setProfileSaving] = useState(false);
  const [profileSuccess, setProfileSuccess] = useState("");
  const [profileError, setProfileError] = useState("");

  // Email Verification State
  const [tokenInput, setTokenInput] = useState("");
  const [showTokenInput, setShowTokenInput] = useState(false);
  const [verifyingToken, setVerifyingToken] = useState(false);
  const [emailVerificationMsg, setEmailVerificationMsg] = useState("");
  const [emailVerificationError, setEmailVerificationError] = useState("");
  const [resendingEmail, setResendingEmail] = useState(false);
  const [cancelingEmail, setCancelingEmail] = useState(false);

  // Account Deactivation State
  const [isDeactivateModalOpen, setIsDeactivateModalOpen] = useState(false);
  const [deactivatePassword, setDeactivatePassword] = useState("");
  const [deactivateError, setDeactivateError] = useState("");
  const [deactivating, setDeactivating] = useState(false);

  // Avatar Modal State
  const [isAvatarModalOpen, setIsAvatarModalOpen] = useState(false);
  const [customAvatarUrl, setCustomAvatarUrl] = useState("");
  const [selectedFile, setSelectedFile] = useState<File | null>(null);
  const [filePreview, setFilePreview] = useState<string | null>(null);
  const [avatarModalError, setAvatarModalError] = useState("");
  const [avatarSaving, setAvatarSaving] = useState(false);
  const fileInputRef = useRef<HTMLInputElement>(null);

  // Password Change Form State
  const [currentPassword, setCurrentPassword] = useState("");
  const [newPassword, setNewPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [showCurrentPassword, setShowCurrentPassword] = useState(false);
  const [showNewPassword, setShowNewPassword] = useState(false);
  const [showConfirmPassword, setShowConfirmPassword] = useState(false);
  const [passwordSaving, setPasswordSaving] = useState(false);
  const [passwordSuccess, setPasswordSuccess] = useState("");
  const [passwordError, setPasswordError] = useState("");

  useEffect(() => {
    if (user) {
      setName(user.name || "");
      setEmail(user.email || "");
      setGroup(user.group || "");
      setCustomAvatarUrl(user.avatar || "");
    }
  }, [user]);

  useEffect(() => {
    if (typeof window !== "undefined") {
      const params = new URLSearchParams(window.location.search);
      const token = params.get("verifyEmailToken");
      if (token) {
        handleVerifyEmailToken(token);
      }
    }
  }, []);

  // Clean up object URL to prevent memory leaks
  useEffect(() => {
    return () => {
      if (filePreview) {
        URL.revokeObjectURL(filePreview);
      }
    };
  }, [filePreview]);

  if (!user) {
    return (
      <div className="flex h-64 items-center justify-center p-6 text-sm text-[#5E6C84]">
        Please sign in to view your profile settings.
      </div>
    );
  }

  // Handle Profile Update
  const handleProfileSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setProfileError("");
    setProfileSuccess("");

    if (!name.trim() || name.trim().length < 2) {
      setProfileError("Full Name must be at least 2 characters.");
      return;
    }

    if (!email.trim() || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim())) {
      setProfileError("Please enter a valid email address.");
      return;
    }

    try {
      setProfileSaving(true);
      const res = await axiosInstance.put(`/api/users/${user.id}`, {
        name: name.trim(),
        email: email.trim().toLowerCase(),
        group: group.trim(),
        avatar: user.avatar,
      });

      updateUser(res.data);
      if (res.data.pendingEmail) {
        setProfileSuccess(
          `Profile details saved. A verification token has been generated for ${res.data.pendingEmail}. Please verify to complete updating your email address.`
        );
      } else {
        setProfileSuccess("Profile updated successfully!");
      }
    } catch (err: any) {
      console.error("Failed to update profile", err);
      setProfileError(
        err.response?.data?.message ||
          err.response?.data?.error ||
          "Failed to update profile. Please try again."
      );
    } finally {
      setProfileSaving(false);
    }
  };

  // Email Verification Handlers
  const handleVerifyEmailToken = async (tokenToVerify?: string) => {
    const tok = tokenToVerify || tokenInput.trim();
    if (!tok) {
      setEmailVerificationError("Please enter the verification token.");
      return;
    }
    try {
      setVerifyingToken(true);
      setEmailVerificationError("");
      setEmailVerificationMsg("");
      const res = await axiosInstance.post("/api/users/verify-email", { token: tok });
      updateUser(res.data);
      setEmail(res.data.email);
      setTokenInput("");
      setShowTokenInput(false);
      setProfileSuccess("Email address successfully verified and updated!");
    } catch (err: any) {
      console.error("Email verification failed", err);
      setEmailVerificationError(
        err.response?.data?.message || err.response?.data?.error || "Invalid or expired verification token."
      );
    } finally {
      setVerifyingToken(false);
    }
  };

  const handleResendEmailVerification = async () => {
    try {
      setResendingEmail(true);
      setEmailVerificationError("");
      const res = await axiosInstance.post(`/api/users/${user.id}/resend-email-verification`);
      updateUser(res.data);
      setEmailVerificationMsg("Verification email resent successfully!");
      setTimeout(() => setEmailVerificationMsg(""), 4000);
    } catch (err: any) {
      setEmailVerificationError(err.response?.data?.message || "Failed to resend verification email.");
    } finally {
      setResendingEmail(false);
    }
  };

  const handleCancelEmailVerification = async () => {
    try {
      setCancelingEmail(true);
      setEmailVerificationError("");
      const res = await axiosInstance.post(`/api/users/${user.id}/cancel-email-verification`);
      updateUser(res.data);
      setEmail(res.data.email);
      setEmailVerificationMsg("Email change request canceled.");
      setTimeout(() => setEmailVerificationMsg(""), 4000);
    } catch (err: any) {
      setEmailVerificationError(err.response?.data?.message || "Failed to cancel email verification.");
    } finally {
      setCancelingEmail(false);
    }
  };

  // Account Deactivation Handler
  const handleDeactivateAccount = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!deactivatePassword) {
      setDeactivateError("Current password is required to deactivate your account.");
      return;
    }
    try {
      setDeactivating(true);
      setDeactivateError("");
      await axiosInstance.post(`/api/users/${user.id}/deactivate`, {
        currentPassword: deactivatePassword,
      });
      logout();
      router.push("/login?deactivated=true");
    } catch (err: any) {
      console.error("Account deactivation failed", err);
      setDeactivateError(
        err.response?.data?.message || err.response?.data?.error || "Failed to deactivate account. Verify your password."
      );
    } finally {
      setDeactivating(false);
    }
  };

  // Handle Local File Selection
  const handleFileSelect = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;

    setAvatarModalError("");

    // Validate file type
    if (!ALLOWED_IMAGE_TYPES.includes(file.type.toLowerCase())) {
      setAvatarModalError(
        "Invalid file format. Only JPG, JPEG, PNG, and WEBP images are supported."
      );
      if (fileInputRef.current) fileInputRef.current.value = "";
      return;
    }

    // Validate file size (max 5 MB)
    if (file.size > MAX_FILE_SIZE_BYTES) {
      const sizeMb = (file.size / (1024 * 1024)).toFixed(1);
      setAvatarModalError(
        `File is too large (${sizeMb} MB). Maximum allowed size is 5 MB.`
      );
      if (fileInputRef.current) fileInputRef.current.value = "";
      return;
    }

    if (filePreview) {
      URL.revokeObjectURL(filePreview);
    }

    const previewUrl = URL.createObjectURL(file);
    setSelectedFile(file);
    setFilePreview(previewUrl);
    setCustomAvatarUrl(""); // Reset preset/custom text url when file is chosen
  };

  // Remove Selected File
  const handleRemoveFile = () => {
    if (filePreview) {
      URL.revokeObjectURL(filePreview);
    }
    setSelectedFile(null);
    setFilePreview(null);
    setAvatarModalError("");
    if (fileInputRef.current) {
      fileInputRef.current.value = "";
    }
  };

  // Select Preset Avatar
  const handleSelectPreset = (presetUrl: string) => {
    handleRemoveFile();
    setCustomAvatarUrl(presetUrl);
    setAvatarModalError("");
  };

  // Handle Apply Avatar (handles both Upload from Device and URLs)
  const handleApplyAvatar = async () => {
    setAvatarModalError("");

    if (selectedFile) {
      // 1. Upload from Device via POST /api/users/{id}/avatar
      try {
        setAvatarSaving(true);
        const formData = new FormData();
        formData.append("file", selectedFile);

        const res = await axiosInstance.post(
          `/api/users/${user.id}/avatar`,
          formData,
          {
            headers: {
              "Content-Type": "multipart/form-data",
            },
          }
        );

        updateUser(res.data);
        setIsAvatarModalOpen(false);
        handleRemoveFile();
        setProfileSuccess("Profile picture uploaded and updated successfully!");
      } catch (err: any) {
        console.error("Failed to upload avatar", err);
        setAvatarModalError(
          err.response?.data?.message ||
            err.response?.data?.error ||
            "Failed to upload profile picture from device."
        );
      } finally {
        setAvatarSaving(false);
      }
    } else if (customAvatarUrl.trim()) {
      // 2. Preset or Custom URL via PUT /api/users/{id}
      try {
        setAvatarSaving(true);
        const res = await axiosInstance.put(`/api/users/${user.id}`, {
          name: user.name,
          email: user.email,
          group: user.group,
          avatar: customAvatarUrl.trim(),
        });

        updateUser(res.data);
        setIsAvatarModalOpen(false);
        setProfileSuccess("Avatar updated successfully!");
      } catch (err: any) {
        console.error("Failed to update avatar", err);
        setAvatarModalError(
          err.response?.data?.message ||
            err.response?.data?.error ||
            "Failed to update avatar."
        );
      } finally {
        setAvatarSaving(false);
      }
    }
  };

  const passwordCriteria = {
    length: newPassword.length >= 8,
    upper: /[A-Z]/.test(newPassword),
    lower: /[a-z]/.test(newPassword),
    number: /[0-9]/.test(newPassword),
    special: /[^A-Za-z0-9]/.test(newPassword),
  };
  const isStrongPassword = Object.values(passwordCriteria).every(Boolean);

  // Handle Password Change
  const handlePasswordSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setPasswordError("");
    setPasswordSuccess("");

    if (!currentPassword) {
      setPasswordError("Please enter your current password.");
      return;
    }

    if (!passwordCriteria.length) {
      setPasswordError("New password must be at least 8 characters long.");
      return;
    }
    if (!passwordCriteria.upper) {
      setPasswordError("New password must contain at least one uppercase letter (A-Z).");
      return;
    }
    if (!passwordCriteria.lower) {
      setPasswordError("New password must contain at least one lowercase letter (a-z).");
      return;
    }
    if (!passwordCriteria.number) {
      setPasswordError("New password must contain at least one number (0-9).");
      return;
    }
    if (!passwordCriteria.special) {
      setPasswordError("New password must contain at least one special character.");
      return;
    }

    if (newPassword === currentPassword) {
      setPasswordError(
        "New password cannot be the same as your current password."
      );
      return;
    }

    if (newPassword !== confirmPassword) {
      setPasswordError("New password and confirm password do not match.");
      return;
    }

    try {
      setPasswordSaving(true);
      const res = await axiosInstance.put(
        `/api/users/${user.id}/change-password`,
        {
          currentPassword,
          newPassword,
          confirmPassword,
        }
      );

      setPasswordSuccess(res.data?.message || "Password changed successfully!");
      setCurrentPassword("");
      setNewPassword("");
      setConfirmPassword("");
    } catch (err: any) {
      console.error("Failed to change password", err);
      setPasswordError(
        err.response?.data?.message ||
          err.response?.data?.error ||
          "Failed to change password. Please verify your current password."
      );
    } finally {
      setPasswordSaving(false);
    }
  };

  // Preview source determination
  const activePreviewUrl = filePreview || customAvatarUrl || user.avatar;

  return (
    <div className="flex h-full flex-col p-6 overflow-auto bg-[#F4F5F7]">
      <div className="mb-6">
        <h1 className="text-2xl font-bold text-[#172B4D] mb-1">
          Profile & Security
        </h1>
        <p className="text-xs text-[#5E6C84]">
          Manage your personal details, credentials, and account security
        </p>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        {/* Profile Overview Card */}
        <Card className="lg:col-span-1 shadow-sm border-[#DFE1E6]">
          <CardHeader>
            <CardTitle className="text-base text-[#172B4D] flex items-center gap-2">
              <UserIcon className="h-4 w-4 text-[#0052CC]" />
              Account Overview
            </CardTitle>
          </CardHeader>
          <CardContent>
            <div className="space-y-5">
              <div className="flex flex-col items-center text-center">
                <div className="relative group mb-3">
                  <Avatar className="h-24 w-24 border-2 border-white shadow-md">
                    <AvatarImage src={getAvatarUrl(user.avatar)} />
                    <AvatarFallback className="text-lg bg-[#0052CC] text-white">
                      {user.name?.charAt(0)?.toUpperCase() || "U"}
                    </AvatarFallback>
                  </Avatar>
                  <button
                    onClick={() => {
                      setAvatarModalError("");
                      setIsAvatarModalOpen(true);
                    }}
                    className="absolute bottom-0 right-0 p-1.5 rounded-full bg-[#0052CC] text-white hover:bg-[#0747A6] shadow transition-colors"
                    title="Change Profile Picture"
                  >
                    <Camera className="h-3.5 w-3.5" />
                  </button>
                </div>
                <h2 className="text-lg font-bold text-[#172B4D]">
                  {user.name}
                </h2>
                <div className="flex items-center gap-2 mt-1">
                  <Badge className="bg-[#0052CC] text-white text-[11px]">
                    {user.role || "USER"}
                  </Badge>
                  {user.group && (
                    <Badge
                      variant="outline"
                      className="text-[11px] text-[#5E6C84]"
                    >
                      {user.group}
                    </Badge>
                  )}
                </div>
              </div>

              <div className="space-y-3 pt-4 border-t border-[#EBECF0]">
                <div className="flex items-center gap-3 text-xs">
                  <Mail className="h-4 w-4 text-[#5E6C84] shrink-0" />
                  <span className="text-[#172B4D] font-medium truncate">
                    {user.email}
                  </span>
                </div>
                <div className="flex items-center gap-3 text-xs">
                  <ShieldCheck className="h-4 w-4 text-emerald-600 shrink-0" />
                  <span className="text-[#172B4D]">JWT Bearer Token Active</span>
                </div>
              </div>

              <Button
                variant="outline"
                size="sm"
                className="w-full text-xs border-[#DFE1E6] hover:bg-gray-100"
                onClick={() => {
                  setAvatarModalError("");
                  setIsAvatarModalOpen(true);
                }}
              >
                <Camera className="h-3.5 w-3.5 mr-2 text-[#0052CC]" />
                Change Profile Picture
              </Button>
            </div>
          </CardContent>
        </Card>

        {/* Right Columns: Personal Info & Password */}
        <div className="lg:col-span-2 space-y-6">
          {/* Personal Information Card */}
          <Card className="shadow-sm border-[#DFE1E6]">
            <CardHeader>
              <CardTitle className="text-base text-[#172B4D]">
                Personal Information
              </CardTitle>
              <CardDescription className="text-xs text-[#5E6C84]">
                Update your display name, contact email, and department team
              </CardDescription>
            </CardHeader>
            <CardContent>
              {profileSuccess && (
                <div className="mb-4 flex items-center gap-2 rounded-md bg-emerald-50 border border-emerald-200 p-2.5 text-xs text-emerald-800">
                  <CheckCircle2 className="h-4 w-4 text-emerald-600 shrink-0" />
                  <span>{profileSuccess}</span>
                </div>
              )}

              {profileError && (
                <div className="mb-4 flex items-center gap-2 rounded-md bg-red-50 border border-red-200 p-2.5 text-xs text-red-800">
                  <AlertCircle className="h-4 w-4 text-red-600 shrink-0" />
                  <span>{profileError}</span>
                </div>
              )}

              <form onSubmit={handleProfileSubmit} className="space-y-4">
                <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                  <div>
                    <label className="text-xs font-semibold text-[#172B4D] mb-1 block">
                      Full Name
                    </label>
                    <Input
                      value={name}
                      onChange={(e) => {
                        setName(e.target.value);
                        setProfileError("");
                      }}
                      placeholder="Your full name"
                      className="h-8 text-xs border-[#DFE1E6] focus-visible:ring-[#0052CC]"
                      required
                    />
                  </div>

                  <div>
                    <label className="text-xs font-semibold text-[#172B4D] mb-1 block">
                      Email Address
                    </label>
                    <Input
                      type="email"
                      value={email}
                      onChange={(e) => {
                        setEmail(e.target.value);
                        setProfileError("");
                      }}
                      placeholder="name@company.com"
                      className="h-8 text-xs border-[#DFE1E6] focus-visible:ring-[#0052CC]"
                      required
                    />
                  </div>
                </div>

                <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                  <div>
                    <label className="text-xs font-semibold text-[#172B4D] mb-1 block">
                      Role (Read-Only)
                    </label>
                    <Input
                      disabled
                      value={user.role || "USER"}
                      className="h-8 text-xs bg-gray-100 text-gray-500 border-[#DFE1E6]"
                    />
                  </div>

                  <div>
                    <label className="text-xs font-semibold text-[#172B4D] mb-1 block">
                      Team / Department
                    </label>
                    <Input
                      value={group}
                      onChange={(e) => setGroup(e.target.value)}
                      placeholder="e.g. Engineering, Product, QA"
                      className="h-8 text-xs border-[#DFE1E6] focus-visible:ring-[#0052CC]"
                    />
                  </div>
                </div>

                <div className="flex justify-end pt-2">
                  <Button
                    type="submit"
                    size="sm"
                    disabled={profileSaving}
                    className="bg-[#0052CC] text-white hover:bg-[#0747A6] text-xs h-8"
                  >
                    <Save className="h-3.5 w-3.5 mr-1.5" />
                    {profileSaving ? "Saving..." : "Save Changes"}
                  </Button>
                </div>
              </form>
            </CardContent>
          </Card>

          {/* Security & Password Card */}
          <Card className="shadow-sm border-[#DFE1E6]">
            <CardHeader>
              <CardTitle className="text-base text-[#172B4D] flex items-center gap-2">
                <Lock className="h-4 w-4 text-[#0052CC]" />
                Security & Password
              </CardTitle>
              <CardDescription className="text-xs text-[#5E6C84]">
                Change your password with current password verification
              </CardDescription>
            </CardHeader>
            <CardContent>
              {passwordSuccess && (
                <div className="mb-4 flex items-center gap-2 rounded-md bg-emerald-50 border border-emerald-200 p-2.5 text-xs text-emerald-800">
                  <CheckCircle2 className="h-4 w-4 text-emerald-600 shrink-0" />
                  <span>{passwordSuccess}</span>
                </div>
              )}

              {passwordError && (
                <div className="mb-4 flex items-center gap-2 rounded-md bg-red-50 border border-red-200 p-2.5 text-xs text-red-800">
                  <AlertCircle className="h-4 w-4 text-red-600 shrink-0" />
                  <span>{passwordError}</span>
                </div>
              )}

              <form onSubmit={handlePasswordSubmit} className="space-y-4">
                <div>
                  <label className="text-xs font-semibold text-[#172B4D] mb-1 block">
                    Current Password
                  </label>
                  <div className="relative">
                    <Input
                      type={showCurrentPassword ? "text" : "password"}
                      value={currentPassword}
                      onChange={(e) => {
                        setCurrentPassword(e.target.value);
                        setPasswordError("");
                      }}
                      placeholder="Enter current password"
                      className="h-8 text-xs pr-8 border-[#DFE1E6] focus-visible:ring-[#0052CC]"
                      required
                    />
                    <button
                      type="button"
                      onClick={() =>
                        setShowCurrentPassword(!showCurrentPassword)
                      }
                      className="absolute right-2 top-2 text-gray-400 hover:text-gray-600"
                    >
                      {showCurrentPassword ? (
                        <EyeOff className="h-4 w-4" />
                      ) : (
                        <Eye className="h-4 w-4" />
                      )}
                    </button>
                  </div>
                </div>

                <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                  <div>
                    <label className="text-xs font-semibold text-[#172B4D] mb-1 block">
                      New Password (min 6 chars)
                    </label>
                    <div className="relative">
                      <Input
                        type={showNewPassword ? "text" : "password"}
                        value={newPassword}
                        onChange={(e) => {
                          setNewPassword(e.target.value);
                          setPasswordError("");
                        }}
                        placeholder="At least 6 characters"
                        className="h-8 text-xs pr-8 border-[#DFE1E6] focus-visible:ring-[#0052CC]"
                        required
                      />
                      <button
                        type="button"
                        onClick={() => setShowNewPassword(!showNewPassword)}
                        className="absolute right-2 top-2 text-gray-400 hover:text-gray-600"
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
                          setPasswordError("");
                        }}
                        placeholder="Re-enter new password"
                        className="h-8 text-xs pr-8 border-[#DFE1E6] focus-visible:ring-[#0052CC]"
                        required
                      />
                      <button
                        type="button"
                        onClick={() =>
                          setShowConfirmPassword(!showConfirmPassword)
                        }
                        className="absolute right-2 top-2 text-gray-400 hover:text-gray-600"
                      >
                        {showConfirmPassword ? (
                          <EyeOff className="h-4 w-4" />
                        ) : (
                          <Eye className="h-4 w-4" />
                        )}
                      </button>
                    </div>
                  </div>
                </div>

                <div className="flex justify-end pt-2">
                  <Button
                    type="submit"
                    size="sm"
                    disabled={
                      passwordSaving ||
                      !currentPassword ||
                      !newPassword ||
                      !confirmPassword
                    }
                    className="bg-[#0052CC] text-white hover:bg-[#0747A6] text-xs h-8"
                  >
                    <Key className="h-3.5 w-3.5 mr-1.5" />
                    {passwordSaving ? "Updating Password..." : "Update Password"}
                  </Button>
                </div>
              </form>
            </CardContent>
          </Card>
        </div>
      </div>

      {/* Enhanced Avatar Selection Modal */}
      <Dialog open={isAvatarModalOpen} onOpenChange={setIsAvatarModalOpen}>
        <DialogContent className="max-w-md">
          <DialogHeader>
            <DialogTitle className="text-base font-bold text-[#172B4D] flex items-center gap-2">
              <Camera className="h-4 w-4 text-[#0052CC]" />
              Choose Profile Picture
            </DialogTitle>
            <DialogDescription className="text-xs text-[#5E6C84]">
              Upload a picture from your device, pick a preset avatar, or enter an image URL.
            </DialogDescription>
          </DialogHeader>

          {/* Modal Error Alert */}
          {avatarModalError && (
            <div className="flex items-center gap-2 rounded-md bg-red-50 border border-red-200 p-2.5 text-xs text-red-800">
              <AlertCircle className="h-4 w-4 text-red-600 shrink-0" />
              <span>{avatarModalError}</span>
            </div>
          )}

          <div className="space-y-4 pt-1">
            {/* 1. Upload from Device Section */}
            <div>
              <label className="text-xs font-semibold text-[#172B4D] block mb-1.5">
                Upload from Device
              </label>

              {/* Hidden file input */}
              <input
                ref={fileInputRef}
                type="file"
                accept=".jpg,.jpeg,.png,.webp,image/jpeg,image/png,image/webp"
                onChange={handleFileSelect}
                className="hidden"
              />

              {!selectedFile ? (
                <button
                  type="button"
                  onClick={() => fileInputRef.current?.click()}
                  className="w-full flex flex-col items-center justify-center gap-1.5 border-2 border-dashed border-[#DFE1E6] hover:border-[#0052CC] hover:bg-[#F4F5F7] rounded-lg p-3 transition-colors cursor-pointer group"
                >
                  <div className="h-8 w-8 rounded-full bg-blue-50 text-[#0052CC] flex items-center justify-center group-hover:scale-105 transition-transform">
                    <Upload className="h-4 w-4" />
                  </div>
                  <span className="text-xs font-semibold text-[#172B4D]">
                    Click to browse and upload image
                  </span>
                  <span className="text-[11px] text-[#5E6C84]">
                    JPG, JPEG, PNG, or WEBP (max 5 MB)
                  </span>
                </button>
              ) : (
                <div className="flex items-center justify-between p-2.5 bg-blue-50/60 border border-blue-200 rounded-lg">
                  <div className="flex items-center gap-2.5 min-w-0">
                    <Avatar className="h-10 w-10 border border-blue-200">
                      <AvatarImage src={filePreview || ""} />
                      <AvatarFallback>IMG</AvatarFallback>
                    </Avatar>
                    <div className="min-w-0">
                      <p className="text-xs font-semibold text-[#172B4D] truncate">
                        {selectedFile.name}
                      </p>
                      <p className="text-[11px] text-[#5E6C84]">
                        {(selectedFile.size / (1024 * 1024)).toFixed(2)} MB • Ready to apply
                      </p>
                    </div>
                  </div>
                  <div className="flex items-center gap-1">
                    <Button
                      type="button"
                      variant="ghost"
                      size="sm"
                      onClick={() => fileInputRef.current?.click()}
                      className="h-7 px-2 text-xs text-[#0052CC] hover:bg-blue-100"
                      title="Replace image"
                    >
                      <RefreshCw className="h-3.5 w-3.5 mr-1" />
                      Replace
                    </Button>
                    <Button
                      type="button"
                      variant="ghost"
                      size="sm"
                      onClick={handleRemoveFile}
                      className="h-7 w-7 p-0 text-gray-500 hover:text-red-600 hover:bg-red-50"
                      title="Remove image"
                    >
                      <X className="h-4 w-4" />
                    </Button>
                  </div>
                </div>
              )}
            </div>

            <div className="relative flex py-1 items-center">
              <div className="flex-grow border-t border-[#DFE1E6]"></div>
              <span className="flex-shrink mx-2 text-[10px] font-bold uppercase text-[#5E6C84]">
                Or select preset
              </span>
              <div className="flex-grow border-t border-[#DFE1E6]"></div>
            </div>

            {/* 2. Preset Avatars Section */}
            <div>
              <div className="grid grid-cols-6 gap-2">
                {AVATAR_PRESETS.map((preset, index) => (
                  <button
                    key={index}
                    type="button"
                    onClick={() => handleSelectPreset(preset)}
                    className={`rounded-full p-0.5 transition-all ${
                      !selectedFile && customAvatarUrl === preset
                        ? "ring-2 ring-[#0052CC] scale-105"
                        : "hover:opacity-80"
                    }`}
                  >
                    <Avatar className="h-9 w-9">
                      <AvatarImage src={preset} />
                      <AvatarFallback>AV</AvatarFallback>
                    </Avatar>
                  </button>
                ))}
              </div>
            </div>

            <div className="relative flex py-1 items-center">
              <div className="flex-grow border-t border-[#DFE1E6]"></div>
              <span className="flex-shrink mx-2 text-[10px] font-bold uppercase text-[#5E6C84]">
                Or custom image URL
              </span>
              <div className="flex-grow border-t border-[#DFE1E6]"></div>
            </div>

            {/* 3. Custom Image URL Input */}
            <div>
              <Input
                value={selectedFile ? "" : customAvatarUrl}
                disabled={!!selectedFile}
                onChange={(e) => {
                  setCustomAvatarUrl(e.target.value);
                  setAvatarModalError("");
                }}
                placeholder={
                  selectedFile
                    ? "Uploaded file selected above"
                    : "https://example.com/avatar.png"
                }
                className="h-8 text-xs border-[#DFE1E6]"
              />
            </div>

            {/* Live Preview Box */}
            {activePreviewUrl && (
              <div className="flex items-center gap-3 p-2 bg-gray-50 rounded border border-[#DFE1E6]">
                <Avatar className="h-10 w-10">
                  <AvatarImage src={getAvatarUrl(activePreviewUrl)} />
                  <AvatarFallback>?</AvatarFallback>
                </Avatar>
                <div className="min-w-0">
                  <span className="text-xs font-semibold text-[#172B4D] block">
                    Live Preview
                  </span>
                  <span className="text-[11px] text-[#5E6C84] truncate block max-w-[260px]">
                    {selectedFile
                      ? `Device file: ${selectedFile.name}`
                      : customAvatarUrl || "Current profile picture"}
                  </span>
                </div>
              </div>
            )}

            {/* Modal Actions */}
            <div className="flex justify-end gap-2 pt-2 border-t border-[#EBECF0]">
              <Button
                type="button"
                variant="ghost"
                size="sm"
                className="text-xs h-8"
                onClick={() => {
                  handleRemoveFile();
                  setIsAvatarModalOpen(false);
                }}
              >
                Cancel
              </Button>
              <Button
                type="button"
                size="sm"
                className="bg-[#0052CC] text-white hover:bg-[#0747A6] text-xs h-8"
                disabled={
                  avatarSaving ||
                  (!selectedFile && !customAvatarUrl.trim())
                }
                onClick={handleApplyAvatar}
              >
                {avatarSaving ? "Applying..." : "Apply Avatar"}
              </Button>
            </div>
          </div>
        </DialogContent>
      </Dialog>
    </div>
  );
};

export default ProfilePage;

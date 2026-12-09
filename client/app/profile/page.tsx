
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
  Camera,
  CheckCircle2,
  Eye,
  EyeOff,
  Key,
  Lock,
  Mail,
  RefreshCw,
  Save,
  ShieldCheck,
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

const MAX_FILE_SIZE_BYTES = 5 * 1024 * 1024;

const ProfilePage = () => {
  const router = useRouter();
  const { user, updateUser, logout } = useAuth();

  const [name, setName] = useState("");
  const [email, setEmail] = useState("");
  const [group, setGroup] = useState("");
  const [emailNotificationsEnabled, setEmailNotificationsEnabled] = useState(true);
  const [profileSaving, setProfileSaving] = useState(false);
  const [profileSuccess, setProfileSuccess] = useState("");
  const [profileError, setProfileError] = useState("");

  const [tokenInput, setTokenInput] = useState("");
  const [showTokenInput, setShowTokenInput] = useState(false);
  const [verifyingToken, setVerifyingToken] = useState(false);
  const [emailVerificationMsg, setEmailVerificationMsg] = useState("");
  const [emailVerificationError, setEmailVerificationError] = useState("");
  const [resendingEmail, setResendingEmail] = useState(false);
  const [cancelingEmail, setCancelingEmail] = useState(false);

  const [isDeactivateModalOpen, setIsDeactivateModalOpen] = useState(false);
  const [deactivatePassword, setDeactivatePassword] = useState("");
  const [deactivateError, setDeactivateError] = useState("");
  const [deactivating, setDeactivating] = useState(false);

  const [isAvatarModalOpen, setIsAvatarModalOpen] = useState(false);
  const [customAvatarUrl, setCustomAvatarUrl] = useState("");
  const [selectedFile, setSelectedFile] = useState<File | null>(null);
  const [filePreview, setFilePreview] = useState<string | null>(null);
  const [avatarModalError, setAvatarModalError] = useState("");
  const [avatarSaving, setAvatarSaving] = useState(false);
  const fileInputRef = useRef<HTMLInputElement>(null);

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
      setEmailNotificationsEnabled(user.emailNotificationsEnabled !== false);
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

  useEffect(() => {
    return () => {
      if (filePreview) {
        URL.revokeObjectURL(filePreview);
      }
    };
  }, [filePreview]);

  if (!user) {
    return (
      <div className="flex min-h-64 items-center justify-center p-4 text-sm text-[#5E6C84]">
        Please sign in to view your profile settings.
      </div>
    );
  }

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
        emailNotificationsEnabled,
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

      const res = await axiosInstance.post("/api/users/verify-email", {
        token: tok,
      });

      updateUser(res.data);
      setEmail(res.data.email);
      setTokenInput("");
      setShowTokenInput(false);
      setProfileSuccess("Email address successfully verified and updated!");
    } catch (err: any) {
      console.error("Email verification failed", err);
      setEmailVerificationError(
        err.response?.data?.message ||
          err.response?.data?.error ||
          "Invalid or expired verification token."
      );
    } finally {
      setVerifyingToken(false);
    }
  };

  const handleResendEmailVerification = async () => {
    try {
      setResendingEmail(true);
      setEmailVerificationError("");

      const res = await axiosInstance.post(
        `/api/users/${user.id}/resend-email-verification`
      );

      updateUser(res.data);
      setEmailVerificationMsg("Verification email resent successfully!");
      setTimeout(() => setEmailVerificationMsg(""), 4000);
    } catch (err: any) {
      setEmailVerificationError(
        err.response?.data?.message ||
          "Failed to resend verification email."
      );
    } finally {
      setResendingEmail(false);
    }
  };

  const handleCancelEmailVerification = async () => {
    try {
      setCancelingEmail(true);
      setEmailVerificationError("");

      const res = await axiosInstance.post(
        `/api/users/${user.id}/cancel-email-verification`
      );

      updateUser(res.data);
      setEmail(res.data.email);
      setEmailVerificationMsg("Email change request canceled.");
      setTimeout(() => setEmailVerificationMsg(""), 4000);
    } catch (err: any) {
      setEmailVerificationError(
        err.response?.data?.message ||
          "Failed to cancel email verification."
      );
    } finally {
      setCancelingEmail(false);
    }
  };

  const handleDeactivateAccount = async (e: React.FormEvent) => {
    e.preventDefault();

    if (!deactivatePassword) {
      setDeactivateError(
        "Current password is required to deactivate your account."
      );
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
        err.response?.data?.message ||
          err.response?.data?.error ||
          "Failed to deactivate account. Verify your password."
      );
    } finally {
      setDeactivating(false);
    }
  };

  const handleFileSelect = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;

    setAvatarModalError("");

    if (!ALLOWED_IMAGE_TYPES.includes(file.type.toLowerCase())) {
      setAvatarModalError(
        "Invalid file format. Only JPG, JPEG, PNG, and WEBP images are supported."
      );

      if (fileInputRef.current) fileInputRef.current.value = "";
      return;
    }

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
    setCustomAvatarUrl("");
  };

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

  const handleSelectPreset = (presetUrl: string) => {
    handleRemoveFile();
    setCustomAvatarUrl(presetUrl);
    setAvatarModalError("");
  };

  const handleApplyAvatar = async () => {
    setAvatarModalError("");

    if (selectedFile) {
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
        setProfileSuccess(
          "Profile picture uploaded and updated successfully!"
        );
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
      setPasswordError(
        "New password must contain at least one uppercase letter (A-Z)."
      );
      return;
    }

    if (!passwordCriteria.lower) {
      setPasswordError(
        "New password must contain at least one lowercase letter (a-z)."
      );
      return;
    }

    if (!passwordCriteria.number) {
      setPasswordError(
        "New password must contain at least one number (0-9)."
      );
      return;
    }

    if (!passwordCriteria.special) {
      setPasswordError(
        "New password must contain at least one special character."
      );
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

      setPasswordSuccess(
        res.data?.message || "Password changed successfully!"
      );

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

  const activePreviewUrl = filePreview || customAvatarUrl || user.avatar;

  return (
    <div className="flex h-full min-h-0 flex-col overflow-auto bg-[#F4F5F7] p-3 sm:p-5 lg:p-6">
      <div className="mb-4 sm:mb-6">
        <h1 className="mb-1 text-xl font-bold text-[#172B4D] sm:text-2xl">
          Profile & Security
        </h1>
        <p className="text-xs leading-relaxed text-[#5E6C84] sm:text-sm">
          Manage your personal details, credentials, and account security
        </p>
      </div>

      <div className="grid min-w-0 grid-cols-1 gap-4 sm:gap-6 lg:grid-cols-3">
        {/* Profile Overview */}
        <Card className="min-w-0 border-[#DFE1E6] shadow-sm lg:col-span-1">
          <CardHeader className="p-4 sm:p-6">
            <CardTitle className="flex items-center gap-2 text-base text-[#172B4D]">
              <UserIcon className="h-4 w-4 text-[#0052CC]" />
              Account Overview
            </CardTitle>
          </CardHeader>

          <CardContent className="p-4 pt-0 sm:p-6 sm:pt-0">
            <div className="space-y-5">
              <div className="flex flex-col items-center text-center">
                <div className="group relative mb-3">
                  <Avatar className="h-24 w-24 border-2 border-white shadow-md">
                    <AvatarImage src={getAvatarUrl(user.avatar)} />
                    <AvatarFallback className="bg-[#0052CC] text-lg text-white">
                      {user.name?.charAt(0)?.toUpperCase() || "U"}
                    </AvatarFallback>
                  </Avatar>

                  <button
                    type="button"
                    onClick={() => {
                      setAvatarModalError("");
                      setIsAvatarModalOpen(true);
                    }}
                    className="absolute bottom-0 right-0 rounded-full bg-[#0052CC] p-1.5 text-white shadow transition-colors hover:bg-[#0747A6]"
                    title="Change Profile Picture"
                  >
                    <Camera className="h-3.5 w-3.5" />
                  </button>
                </div>

                <h2 className="max-w-full break-words text-lg font-bold text-[#172B4D]">
                  {user.name}
                </h2>

                <div className="mt-1 flex flex-wrap items-center justify-center gap-2">
                  <Badge className="bg-[#0052CC] text-[11px] text-white">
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

              <div className="space-y-3 border-t border-[#EBECF0] pt-4">
                <div className="flex min-w-0 items-center gap-3 text-xs">
                  <Mail className="h-4 w-4 shrink-0 text-[#5E6C84]" />
                  <span className="min-w-0 break-all font-medium text-[#172B4D]">
                    {user.email}
                  </span>
                </div>

                <div className="flex items-center gap-3 text-xs">
                  <ShieldCheck className="h-4 w-4 shrink-0 text-emerald-600" />
                  <span className="text-[#172B4D]">
                    JWT Bearer Token Active
                  </span>
                </div>
              </div>

              <Button
                variant="outline"
                size="sm"
                className="h-9 w-full border-[#DFE1E6] text-xs hover:bg-gray-100"
                onClick={() => {
                  setAvatarModalError("");
                  setIsAvatarModalOpen(true);
                }}
              >
                <Camera className="mr-2 h-3.5 w-3.5 text-[#0052CC]" />
                Change Profile Picture
              </Button>
            </div>
          </CardContent>
        </Card>

        {/* Personal Information and Security */}
        <div className="min-w-0 space-y-4 sm:space-y-6 lg:col-span-2">
          <Card className="min-w-0 border-[#DFE1E6] shadow-sm">
            <CardHeader className="p-4 sm:p-6">
              <CardTitle className="text-base text-[#172B4D]">
                Personal Information
              </CardTitle>
              <CardDescription className="text-xs leading-relaxed text-[#5E6C84]">
                Update your display name, contact email, and department team
              </CardDescription>
            </CardHeader>

            <CardContent className="p-4 pt-0 sm:p-6 sm:pt-0">
              {profileSuccess && (
                <div className="mb-4 flex items-start gap-2 rounded-md border border-emerald-200 bg-emerald-50 p-2.5 text-xs text-emerald-800">
                  <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-600" />
                  <span className="break-words">{profileSuccess}</span>
                </div>
              )}

              {profileError && (
                <div className="mb-4 flex items-start gap-2 rounded-md border border-red-200 bg-red-50 p-2.5 text-xs text-red-800">
                  <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
                  <span className="break-words">{profileError}</span>
                </div>
              )}

              <form onSubmit={handleProfileSubmit} className="space-y-4">
                <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
                  <div className="min-w-0">
                    <label className="mb-1 block text-xs font-semibold text-[#172B4D]">
                      Full Name
                    </label>
                    <Input
                      value={name}
                      onChange={(e) => {
                        setName(e.target.value);
                        setProfileError("");
                      }}
                      placeholder="Your full name"
                      className="h-9 w-full border-[#DFE1E6] text-sm focus-visible:ring-[#0052CC]"
                      required
                    />
                  </div>

                  <div className="min-w-0">
                    <label className="mb-1 block text-xs font-semibold text-[#172B4D]">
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
                      className="h-9 w-full border-[#DFE1E6] text-sm focus-visible:ring-[#0052CC]"
                      required
                    />
                  </div>
                </div>

                <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
                  <div className="min-w-0">
                    <label className="mb-1 block text-xs font-semibold text-[#172B4D]">
                      Role (Read-Only)
                    </label>
                    <Input
                      disabled
                      value={user.role || "USER"}
                      className="h-9 w-full border-[#DFE1E6] bg-gray-100 text-sm text-gray-500"
                    />
                  </div>

                  <div className="min-w-0">
                    <label className="mb-1 block text-xs font-semibold text-[#172B4D]">
                      Team / Department
                    </label>
                    <Input
                      value={group}
                      onChange={(e) => setGroup(e.target.value)}
                      placeholder="e.g. Engineering, Product, QA"
                      className="h-9 w-full border-[#DFE1E6] text-sm focus-visible:ring-[#0052CC]"
                    />
                  </div>
                </div>

                <label className="flex items-start gap-3 rounded-md border border-[#DFE1E6] p-3 text-sm">
                  <input
                    type="checkbox"
                    checked={emailNotificationsEnabled}
                    onChange={(e) => setEmailNotificationsEnabled(e.target.checked)}
                    className="mt-0.5 h-4 w-4 accent-[#0052CC]"
                  />
                  <span>
                    <span className="block font-semibold text-[#172B4D]">Email Notifications</span>
                    <span className="block text-xs text-[#5E6C84]">Receive important issue updates and deadline reminders by email. In-app notifications remain enabled.</span>
                  </span>
                </label>

                <div className="flex flex-col justify-end gap-2 pt-2 sm:flex-row">
                  <Button
                    type="submit"
                    size="sm"
                    disabled={profileSaving}
                    className="h-9 w-full bg-[#0052CC] text-xs text-white hover:bg-[#0747A6] sm:w-auto"
                  >
                    <Save className="mr-1.5 h-3.5 w-3.5" />
                    {profileSaving ? "Saving..." : "Save Changes"}
                  </Button>
                </div>
              </form>
            </CardContent>
          </Card>

          {/* Security and Password */}
          <Card className="min-w-0 border-[#DFE1E6] shadow-sm">
            <CardHeader className="p-4 sm:p-6">
              <CardTitle className="flex items-center gap-2 text-base text-[#172B4D]">
                <Lock className="h-4 w-4 text-[#0052CC]" />
                Security & Password
              </CardTitle>
              <CardDescription className="text-xs leading-relaxed text-[#5E6C84]">
                Change your password with current password verification
              </CardDescription>
            </CardHeader>

            <CardContent className="p-4 pt-0 sm:p-6 sm:pt-0">
              {passwordSuccess && (
                <div className="mb-4 flex items-start gap-2 rounded-md border border-emerald-200 bg-emerald-50 p-2.5 text-xs text-emerald-800">
                  <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-600" />
                  <span>{passwordSuccess}</span>
                </div>
              )}

              {passwordError && (
                <div className="mb-4 flex items-start gap-2 rounded-md border border-red-200 bg-red-50 p-2.5 text-xs text-red-800">
                  <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
                  <span>{passwordError}</span>
                </div>
              )}

              <form onSubmit={handlePasswordSubmit} className="space-y-4">
                <div className="min-w-0">
                  <label className="mb-1 block text-xs font-semibold text-[#172B4D]">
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
                      className="h-9 w-full border-[#DFE1E6] pr-10 text-sm focus-visible:ring-[#0052CC]"
                      required
                    />

                    <button
                      type="button"
                      onClick={() =>
                        setShowCurrentPassword(!showCurrentPassword)
                      }
                      className="absolute right-3 top-1/2 -translate-y-1/2 text-gray-400 hover:text-gray-600"
                    >
                      {showCurrentPassword ? (
                        <EyeOff className="h-4 w-4" />
                      ) : (
                        <Eye className="h-4 w-4" />
                      )}
                    </button>
                  </div>
                </div>

                <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
                  <div className="min-w-0">
                    <label className="mb-1 block text-xs font-semibold text-[#172B4D]">
                      New Password (min 8 chars)
                    </label>

                    <div className="relative">
                      <Input
                        type={showNewPassword ? "text" : "password"}
                        value={newPassword}
                        onChange={(e) => {
                          setNewPassword(e.target.value);
                          setPasswordError("");
                        }}
                        placeholder="At least 8 characters"
                        className="h-9 w-full border-[#DFE1E6] pr-10 text-sm focus-visible:ring-[#0052CC]"
                        required
                      />

                      <button
                        type="button"
                        onClick={() => setShowNewPassword(!showNewPassword)}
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

                  <div className="min-w-0">
                    <label className="mb-1 block text-xs font-semibold text-[#172B4D]">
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
                        className="h-9 w-full border-[#DFE1E6] pr-10 text-sm focus-visible:ring-[#0052CC]"
                        required
                      />

                      <button
                        type="button"
                        onClick={() =>
                          setShowConfirmPassword(!showConfirmPassword)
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
                </div>

                {newPassword.length > 0 && (
                  <div className="space-y-2 rounded-md border border-[#DFE1E6] bg-gray-50 p-3">
                    <p className="text-xs font-semibold text-[#172B4D]">
                      Password requirements
                    </p>

                    {[
                      ["At least 8 characters", passwordCriteria.length],
                      ["One uppercase letter (A-Z)", passwordCriteria.upper],
                      ["One lowercase letter (a-z)", passwordCriteria.lower],
                      ["One number (0-9)", passwordCriteria.number],
                      ["One special character", passwordCriteria.special],
                    ].map(([label, passed]) => (
                      <div
                        key={String(label)}
                        className="flex items-center gap-2 text-xs"
                      >
                        <CheckCircle2
                          className={`h-3.5 w-3.5 ${
                            passed ? "text-emerald-600" : "text-gray-300"
                          }`}
                        />
                        <span
                          className={
                            passed ? "text-emerald-700" : "text-[#5E6C84]"
                          }
                        >
                          {label}
                        </span>
                      </div>
                    ))}

                    <p
                      className={`text-xs font-medium ${
                        isStrongPassword
                          ? "text-emerald-700"
                          : "text-[#5E6C84]"
                      }`}
                    >
                      {isStrongPassword
                        ? "Password meets all requirements."
                        : "Complete all requirements to continue."}
                    </p>
                  </div>
                )}



                <div className="flex flex-col justify-end gap-2 pt-2 sm:flex-row">
                  <Button
                    type="submit"
                    size="sm"
                    disabled={
                      passwordSaving ||
                      !currentPassword ||
                      !newPassword ||
                      !confirmPassword
                    }
                    className="h-9 w-full bg-[#0052CC] text-xs text-white hover:bg-[#0747A6] sm:w-auto"
                  >
                    <Key className="mr-1.5 h-3.5 w-3.5" />
                    {passwordSaving
                      ? "Updating Password..."
                      : "Update Password"}
                  </Button>
                </div>
              </form>
            </CardContent>
          </Card>
        </div>
      </div>

      {/* Account Deactivation Section */}
      <Card className="mt-6 border-red-200">
        <CardHeader>
          <CardTitle className="text-base font-bold text-red-700">
            Account Deactivation
          </CardTitle>
          <CardDescription className="text-xs text-[#5E6C84]">
            Deactivate your account if you no longer want to use this account.
            You will not be able to log in after deactivation.
          </CardDescription>
        </CardHeader>

        <CardContent>
          <div className="flex flex-col justify-between gap-3 sm:flex-row sm:items-center">
            <p className="text-xs leading-relaxed text-[#5E6C84]">
              Your account will be deactivated after password verification.
              This action will sign you out.
            </p>

            <Button
              type="button"
              variant="destructive"
              size="sm"
              className="w-full sm:w-auto"
              onClick={() => {
                setDeactivatePassword("");
                setDeactivateError("");
                setIsDeactivateModalOpen(true);
              }}
            >
              Deactivate Account
            </Button>
          </div>
        </CardContent>
      </Card>

      {/* Avatar Selection Modal */}
      <Dialog open={isAvatarModalOpen} onOpenChange={setIsAvatarModalOpen}>
        <DialogContent className="max-h-[90dvh] w-[calc(100%-1rem)] max-w-md overflow-y-auto rounded-lg p-4 sm:p-6">
          <DialogHeader>
            <DialogTitle className="flex items-center gap-2 text-base font-bold text-[#172B4D]">
              <Camera className="h-4 w-4 text-[#0052CC]" />
              Choose Profile Picture
            </DialogTitle>

            <DialogDescription className="text-xs leading-relaxed text-[#5E6C84]">
              Upload a picture from your device, pick a preset avatar, or enter
              an image URL.
            </DialogDescription>
          </DialogHeader>

          {avatarModalError && (
            <div className="flex items-start gap-2 rounded-md border border-red-200 bg-red-50 p-2.5 text-xs text-red-800">
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
              <span>{avatarModalError}</span>
            </div>
          )}

          <div className="space-y-4 pt-1">
            <div>
              <label className="mb-1.5 block text-xs font-semibold text-[#172B4D]">
                Upload from Device
              </label>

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
                  className="group flex w-full cursor-pointer flex-col items-center justify-center gap-1.5 rounded-lg border-2 border-dashed border-[#DFE1E6] p-4 transition-colors hover:border-[#0052CC] hover:bg-[#F4F5F7]"
                >
                  <div className="flex h-9 w-9 items-center justify-center rounded-full bg-blue-50 text-[#0052CC] transition-transform group-hover:scale-105">
                    <Upload className="h-4 w-4" />
                  </div>

                  <span className="text-center text-xs font-semibold text-[#172B4D]">
                    Click to browse and upload image
                  </span>

                  <span className="text-center text-[11px] text-[#5E6C84]">
                    JPG, JPEG, PNG, or WEBP (max 5 MB)
                  </span>
                </button>
              ) : (
                <div className="flex min-w-0 flex-col gap-3 rounded-lg border border-blue-200 bg-blue-50/60 p-2.5 sm:flex-row sm:items-center sm:justify-between">
                  <div className="flex min-w-0 items-center gap-2.5">
                    <Avatar className="h-10 w-10 shrink-0 border border-blue-200">
                      <AvatarImage src={filePreview || ""} />
                      <AvatarFallback>IMG</AvatarFallback>
                    </Avatar>

                    <div className="min-w-0">
                      <p className="truncate text-xs font-semibold text-[#172B4D]">
                        {selectedFile.name}
                      </p>
                      <p className="text-[11px] text-[#5E6C84]">
                        {(selectedFile.size / (1024 * 1024)).toFixed(2)} MB •
                        Ready to apply
                      </p>
                    </div>
                  </div>

                  <div className="flex items-center justify-end gap-1">
                    <Button
                      type="button"
                      variant="ghost"
                      size="sm"
                      onClick={() => fileInputRef.current?.click()}
                      className="h-8 px-2 text-xs text-[#0052CC] hover:bg-blue-100"
                      title="Replace image"
                    >
                      <RefreshCw className="mr-1 h-3.5 w-3.5" />
                      Replace
                    </Button>

                    <Button
                      type="button"
                      variant="ghost"
                      size="sm"
                      onClick={handleRemoveFile}
                      className="h-8 w-8 p-0 text-gray-500 hover:bg-red-50 hover:text-red-600"
                      title="Remove image"
                    >
                      <X className="h-4 w-4" />
                    </Button>
                  </div>
                </div>
              )}
            </div>

            <div className="relative flex items-center py-1">
              <div className="flex-grow border-t border-[#DFE1E6]" />
              <span className="mx-2 flex-shrink text-[10px] font-bold uppercase text-[#5E6C84]">
                Or select preset
              </span>
              <div className="flex-grow border-t border-[#DFE1E6]" />
            </div>

            <div>
              <div className="grid grid-cols-3 gap-3 sm:grid-cols-6">
                {AVATAR_PRESETS.map((preset, index) => (
                  <button
                    key={index}
                    type="button"
                    onClick={() => handleSelectPreset(preset)}
                    aria-label={`Select avatar ${index + 1}`}
                    className={`mx-auto rounded-full p-0.5 transition-all ${
                      !selectedFile && customAvatarUrl === preset
                        ? "scale-105 ring-2 ring-[#0052CC]"
                        : "hover:opacity-80"
                    }`}
                  >
                    <Avatar className="h-11 w-11 sm:h-9 sm:w-9">
                      <AvatarImage src={preset} />
                      <AvatarFallback>AV</AvatarFallback>
                    </Avatar>
                  </button>
                ))}
              </div>
            </div>

            <div className="relative flex items-center py-1">
              <div className="flex-grow border-t border-[#DFE1E6]" />
              <span className="mx-2 flex-shrink text-center text-[10px] font-bold uppercase text-[#5E6C84]">
                Or custom image URL
              </span>
              <div className="flex-grow border-t border-[#DFE1E6]" />
            </div>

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
                className="h-9 w-full border-[#DFE1E6] text-sm"
              />
            </div>

            {activePreviewUrl && (
              <div className="flex min-w-0 items-center gap-3 rounded border border-[#DFE1E6] bg-gray-50 p-2">
                <Avatar className="h-10 w-10 shrink-0">
                  <AvatarImage src={getAvatarUrl(activePreviewUrl)} />
                  <AvatarFallback>?</AvatarFallback>
                </Avatar>

                <div className="min-w-0">
                  <span className="block text-xs font-semibold text-[#172B4D]">
                    Live Preview
                  </span>

                  <span className="block break-all text-[11px] text-[#5E6C84]">
                    {selectedFile
                      ? `Device file: ${selectedFile.name}`
                      : customAvatarUrl || "Current profile picture"}
                  </span>
                </div>
              </div>
            )}

            <div className="flex flex-col-reverse gap-2 border-t border-[#EBECF0] pt-3 sm:flex-row sm:justify-end">
              <Button
                type="button"
                variant="ghost"
                size="sm"
                className="h-9 w-full text-xs sm:w-auto"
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
                className="h-9 w-full bg-[#0052CC] text-xs text-white hover:bg-[#0747A6] sm:w-auto"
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

      {/* Account Deactivation Confirmation Modal */}
      <Dialog
        open={isDeactivateModalOpen}
        onOpenChange={(open) => {
          setIsDeactivateModalOpen(open);
          if (!open) {
            setDeactivatePassword("");
            setDeactivateError("");
          }
        }}
      >
        <DialogContent className="w-[calc(100%-1rem)] max-w-md rounded-lg p-4 sm:p-6">
          <DialogHeader>
            <DialogTitle className="text-base font-bold text-red-700">
              Confirm Account Deactivation
            </DialogTitle>
            <DialogDescription className="text-xs leading-relaxed text-[#5E6C84]">
              This will deactivate your account and sign you out. You will no
              longer be able to log in with this account. Enter your current
              password to confirm.
            </DialogDescription>
          </DialogHeader>

          <form onSubmit={handleDeactivateAccount} className="space-y-4">
            <div>
              <label className="mb-1 block text-xs font-semibold text-[#172B4D]">
                Current Password
              </label>
              <Input
                type="password"
                value={deactivatePassword}
                onChange={(e) => {
                  setDeactivatePassword(e.target.value);
                  setDeactivateError("");
                }}
                placeholder="Enter your current password"
                autoComplete="current-password"
                className="h-9 w-full border-[#DFE1E6] text-sm"
                required
              />
            </div>

            {deactivateError && (
              <p
                role="alert"
                className="rounded-md border border-red-200 bg-red-50 p-2 text-xs text-red-700"
              >
                {deactivateError}
              </p>
            )}

            <div className="flex flex-col-reverse gap-2 sm:flex-row sm:justify-end">
              <Button
                type="button"
                variant="ghost"
                size="sm"
                className="w-full text-xs sm:w-auto"
                disabled={deactivating}
                onClick={() => {
                  setIsDeactivateModalOpen(false);
                  setDeactivatePassword("");
                  setDeactivateError("");
                }}
              >
                Cancel
              </Button>

              <Button
                type="submit"
                variant="destructive"
                size="sm"
                className="w-full text-xs sm:w-auto"
                disabled={deactivating || !deactivatePassword.trim()}
              >
                {deactivating ? "Deactivating..." : "Confirm Deactivation"}
              </Button>
            </div>
          </form>
        </DialogContent>
      </Dialog>
    </div>
  );
};

export default ProfilePage;

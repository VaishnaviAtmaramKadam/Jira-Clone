
"use client";

import {
  Bell,
  ChevronDown,
  FolderKanban,
  LayoutDashboard,
  ListTodo,
  LogOut,
  Plus,
  Search,
  Settings,
  Users,
  PanelLeftClose,
  PanelLeftOpen,
  Menu,
  X,
} from "lucide-react";

import { useRouter } from "next/navigation";
import { useEffect, useRef, useState } from "react";
import { Input } from "./ui/input";
import Link from "next/link";
import { Avatar, AvatarFallback, AvatarImage } from "./ui/avatar";
import { Button } from "./ui/button";
import CreateIssuemodel from "./CreateIssuemodel";
import NotificationBell from "./NotificationBell";
import { useAuth } from "@/lib/AuthContext";
import type { Project } from "@/lib/AuthContext";
import axiosInstance from "@/lib/Axiosinstance";
import { getAvatarUrl } from "@/lib/utils";

const Sidebar = () => {
  const router = useRouter();

  const { user, logout, selectedProject, setSelectedProject } = useAuth();

  const [project, setProject] = useState<Project[]>([]);
  const [loading, setloading] = useState(false);
  const [showprojectmenu, setShowprojectmenu] = useState(false);
  const [showcreateissuemodel, setShowcreateissuemodel] = useState(false);
  const [searchQuery, setSearchQuery] = useState("");

  // Desktop sidebar collapse state
  const [isCollapsed, setIsCollapsed] = useState(false);

  // Mobile sidebar state
  const [isMobileOpen, setIsMobileOpen] = useState(false);
  const sidebarRef = useRef<HTMLDivElement>(null);

  // Collapse the expanded desktop sidebar when the user interacts outside it.
  useEffect(() => {
    if (isCollapsed || isMobileOpen) return;

    const handleOutsidePointer = (event: PointerEvent) => {
      if (
        window.matchMedia("(min-width: 768px)").matches &&
        sidebarRef.current &&
        !sidebarRef.current.contains(event.target as Node)
      ) {
        setIsCollapsed(true);
      }
    };

    document.addEventListener("pointerdown", handleOutsidePointer);
    return () => document.removeEventListener("pointerdown", handleOutsidePointer);
  }, [isCollapsed, isMobileOpen]);

  // Fetch projects
  useEffect(() => {
    if (!user) return;

    const fetchProjects = async () => {
      try {
        const res = await axiosInstance.get("/api/projects");

        const userProjects = Array.isArray(res.data) ? res.data : [];

        setProject(userProjects);

        const isSelectedValid =
          selectedProject &&
          userProjects.some((p: any) => p.id === selectedProject.id);

        if (!isSelectedValid && userProjects.length > 0) {
          setSelectedProject(userProjects[0]);
        }
      } catch (error) {
        console.error(error);
      } finally {
        setloading(false);
      }
    };

    fetchProjects();
  }, [user]);

  const redirectproject = () => {
    router.push("/create-project");
    setIsMobileOpen(false);
  };

  const HandleLogout = () => {
    logout();
    setIsMobileOpen(false);
    router.push("/login");
  };

  const showLabels = !isCollapsed || isMobileOpen;

  if (loading) {
    return (
      <div className="flex h-screen w-64 items-center justify-center border-r bg-[#F4F5F7]">
        <span className="text-sm text-[#6B778C]">
          Loading projects…
        </span>
      </div>
    );
  }

  return (
    <>
      {/* Mobile Menu Button */}
      <button
        type="button"
        onClick={() => setIsMobileOpen(true)}
        className="fixed left-4 top-4 z-[60] flex h-10 w-10 items-center justify-center rounded-md border bg-white text-[#172B4D] shadow-md md:hidden"
        aria-label="Open navigation menu"
      >
        <Menu className="h-5 w-5" />
      </button>

      {/* Mobile Overlay */}
      {isMobileOpen && (
        <button
          type="button"
          aria-label="Close navigation menu"
          onClick={() => setIsMobileOpen(false)}
          className="fixed inset-0 z-40 bg-black/40 md:hidden"
        />
      )}

      {/* Sidebar */}
      <div
        ref={sidebarRef}
        className={`fixed inset-y-0 left-0 z-50 flex h-dvh w-72 flex-col overflow-y-auto overflow-x-hidden overscroll-contain border-r bg-[#F4F5F7] text-[#42526E] [touch-action:pan-y] text-[#42526E] transition-all duration-300 ease-in-out
        ${isMobileOpen ? "translate-x-0" : "-translate-x-full"}
        md:sticky md:top-0 md:z-auto md:translate-x-0 md:shrink-0 overscroll-contain [touch-action:pan-y]
        ${isCollapsed ? "md:w-20" : "md:w-64"}`}
      >
        {/* Header */}
        <div
          className={`flex items-center ${
            isCollapsed && !isMobileOpen
              ? "md:justify-center"
              : "justify-between"
          } gap-2 p-4 pt-6`}
        >
          <div className="flex min-w-0 items-center gap-2">
            <div className="flex h-8 w-8 shrink-0 items-center justify-center rounded bg-[#0052CC] text-white">
              <FolderKanban className="h-5 w-5" />
            </div>

            {showLabels && (
              <span className="text-xl font-bold tracking-tight text-[#172B4D] whitespace-nowrap">
                Jira Clone
              </span>
            )}
          </div>

          {/* Desktop Collapse Button */}
          <button
            type="button"
            onClick={() => setIsCollapsed(!isCollapsed)}
            className="hidden rounded p-1.5 hover:bg-[#EBECF0] md:block"
            title={isCollapsed ? "Expand sidebar" : "Collapse sidebar"}
            aria-label={isCollapsed ? "Expand sidebar" : "Collapse sidebar"}
          >
            {isCollapsed ? (
              <PanelLeftOpen className="h-5 w-5" />
            ) : (
              <PanelLeftClose className="h-5 w-5" />
            )}
          </button>

          {/* Mobile Close Button */}
          <button
            type="button"
            onClick={() => setIsMobileOpen(false)}
            className="rounded p-1.5 hover:bg-[#EBECF0] md:hidden"
            aria-label="Close sidebar"
          >
            <X className="h-5 w-5" />
          </button>

          {/* Notification Bell */}
          <div className="md:hidden">
            <NotificationBell />
          </div>

          <div className="hidden md:block">
            <NotificationBell />
          </div>
        </div>

        {/* Project Selector */}
        {showLabels && selectedProject && (
          <div className="border-b px-2 py-3">
            <div className="relative">
              <button
                onClick={() => setShowprojectmenu(!showprojectmenu)}
                className="flex w-full items-center gap-2 rounded border border-[#DFE1E6] bg-white px-3 py-2 text-sm transition-colors hover:border-[#0052CC]"
              >
                <div className="h-3 w-3 shrink-0 rounded-full bg-blue-500" />

                <span className="flex-1 truncate text-left font-medium text-[#172B4D]">
                  {selectedProject?.name}
                </span>

                <ChevronDown
                  className={`h-4 w-4 shrink-0 transition-transform ${
                    showprojectmenu ? "rotate-180" : ""
                  }`}
                />
              </button>

              {showprojectmenu && (
                <div className="absolute left-2 right-2 top-10 z-50 rounded border border-[#DFE1E6] bg-white shadow-lg">
                  {project.map((p: any) => (
                    <button
                      key={p.id}
                      onClick={() => {
                        setSelectedProject(p);
                        setShowprojectmenu(false);
                      }}
                      className="flex w-full items-center gap-2 px-3 py-2 text-left text-sm text-[#42526E] hover:bg-[#EBECF0]"
                    >
                      <div className="h-3 w-3 shrink-0 rounded-full bg-blue-500" />
                      <span className="truncate">{p.name}</span>
                    </button>
                  ))}

                  <div className="border-t px-3 py-2">
                    <button
                      onClick={redirectproject}
                      className="flex w-full items-center gap-2 px-1 py-1.5 text-left text-sm text-[#0052CC] hover:bg-[#EBECF0]"
                    >
                      <Plus className="h-4 w-4" />
                      Create project
                    </button>
                  </div>
                </div>
              )}
            </div>
          </div>
        )}

        {/* Navigation Area */}
        <div className="min-h-0 flex-1 overflow-visible px-2 py-4">
          {/* Search */}
          {showLabels && (
            <form
              className="mb-6 flex gap-1 px-2"
              onSubmit={(event) => {
                event.preventDefault();
                const query = searchQuery.trim();
                if (!query) return;
                router.push(`/?search=${encodeURIComponent(query)}`);
                setIsMobileOpen(false);
              }}
            >
              <div className="relative min-w-0 flex-1">
                <Search className="absolute left-2 top-2.5 h-4 w-4 text-muted-foreground" />
                <Input
                  placeholder="Search issues..."
                  value={searchQuery}
                  onChange={(event) => setSearchQuery(event.target.value)}
                  className="h-9 bg-white pl-8 focus-visible:ring-[#0052CC]"
                  aria-label="Search issues"
                />
              </div>
              <Button
                type="submit"
                size="icon"
                aria-label="Search issues"
                title="Search issues"
                disabled={!searchQuery.trim()}
                className="h-9 w-9 shrink-0 bg-[#0052CC] text-white hover:bg-[#0747A6] disabled:opacity-50"
              >
                <Search className="h-4 w-4" />
              </Button>
            </form>
          )}

          {/* Navigation Links */}
          <nav className="space-y-1">
            <NavItem
              href="/"
              icon={<LayoutDashboard className="h-5 w-5 shrink-0" />}
              label="Kanban Board"
              collapsed={!showLabels}
              onNavigate={() => setIsMobileOpen(false)}
            />

            <NavItem
              href="/backlog"
              icon={<ListTodo className="h-5 w-5 shrink-0" />}
              label="Backlog"
              collapsed={!showLabels}
              onNavigate={() => setIsMobileOpen(false)}
            />

            <NavItem
              href="/projects"
              icon={<FolderKanban className="h-5 w-5 shrink-0" />}
              label="Projects"
              collapsed={!showLabels}
              onNavigate={() => setIsMobileOpen(false)}
            />

            <NavItem
              href="/team"
              icon={<Users className="h-5 w-5 shrink-0" />}
              label="Team"
              collapsed={!showLabels}
              onNavigate={() => setIsMobileOpen(false)}
            />

            <NavItem
              href="/notifications"
              icon={<Bell className="h-5 w-5 shrink-0" />}
              label="Notifications"
              collapsed={!showLabels}
              onNavigate={() => setIsMobileOpen(false)}
            />

            <NavItem
              href="/profile"
              icon={<Settings className="h-5 w-5 shrink-0" />}
              label="Profile"
              collapsed={!showLabels}
              onNavigate={() => setIsMobileOpen(false)}
            />
          </nav>
        </div>

        {/* Footer */}
        <div className="space-y-3 border-t p-4">
          {/* User Profile */}
          {user && (
            <div
              className={`flex items-center gap-2 rounded bg-white px-2 py-2 ${
                !showLabels ? "md:justify-center" : ""
              }`}
              title={!showLabels ? user?.name : ""}
            >
              <Avatar className="h-8 w-8 shrink-0">
                <AvatarImage src={getAvatarUrl(user?.avatar)} />

                <AvatarFallback className="bg-blue-100 text-blue-700">
                  {user?.name.charAt(0)}
                </AvatarFallback>
              </Avatar>

              {showLabels && (
                <div className="min-w-0 flex-1">
                  <p className="truncate text-xs font-semibold text-[#172B4D]">
                    {user?.name}
                  </p>

                  <p className="truncate text-xs text-[#6B778C]">
                    {user?.email}
                  </p>
                </div>
              )}
            </div>
          )}

          {/* Create Issue */}
          <Button
            className={`w-full gap-2 bg-[#0052CC] text-white hover:bg-[#0747A6] ${
              showLabels ? "justify-start" : "md:justify-center"
            }`}
            onClick={() => {
              setShowcreateissuemodel(true);
              setIsMobileOpen(false);
            }}
            title={!showLabels ? "Create Issue" : ""}
          >
            <Plus className="h-4 w-4 shrink-0" />
            {showLabels && <span>Create Issue</span>}
          </Button>

          {/* Logout */}
          <Button
            variant="ghost"
            className={`w-full gap-2 text-[#42526E] hover:bg-[#EBECF0] ${
              showLabels ? "justify-start" : "md:justify-center"
            }`}
            onClick={HandleLogout}
            title={!showLabels ? "Log out" : ""}
          >
            <LogOut className="h-4 w-4 shrink-0" />
            {showLabels && <span>Log out</span>}
          </Button>
        </div>

        {/* Create Issue Modal */}
        <CreateIssuemodel
          isOpen={showcreateissuemodel}
          onClose={() => setShowcreateissuemodel(false)}
        />
      </div>
    </>
  );
};

export default Sidebar;

// Navigation Item Component
function NavItem({
  href,
  icon,
  label,
  active,
  collapsed,
  onNavigate,
}: any) {
  return (
    <Link
      href={href}
      onClick={onNavigate}
      title={collapsed ? label : ""}
      className={`flex items-center ${
        collapsed ? "justify-center" : "gap-3"
      } rounded px-2 py-2 text-sm font-medium transition-colors ${
        active
          ? "bg-[#DEEBFF] text-[#0052CC]"
          : "text-[#42526E] hover:bg-[#EBECF0]"
      }`}
    >
      {icon}
      {!collapsed && <span>{label}</span>}
    </Link>
  );
}

import type { InterviewType, InterviewTrack, QuestionKind, SessionOrigin } from "@/lib/api";

// ── One place for interview-type + session-status colours & labels. ──
// Change a colour here and it updates everywhere (dashboard, journey, reports, report).

export const TYPE_LABEL: Record<QuestionKind, string> = {
  HR: "HR", TECHNICAL: "Technical", BEHAVIORAL: "Behavioral", PROJECT: "Project", KNOWLEDGE: "Study",
};
/** Sessions started from the Resume / Study tabs — how they're named in lists and reports. */
export const ORIGIN_LABEL: Record<SessionOrigin, string> = {
  RESUME: "Resume questions", NOTES: "Study · your notes", SUBJECT: "Study", PLAN: "Upcoming interview",
};
export const ORIGIN_COLOR: Record<SessionOrigin, string> = {
  RESUME: "var(--track-resume)", NOTES: "var(--track-study)", SUBJECT: "var(--track-study)", PLAN: "var(--brand)",
};

// Considered categorical palette — deliberately distinct from the brand magenta,
// which is reserved for the readiness metric itself.
export const TYPE_COLOR: Record<QuestionKind, string> = {
  HR: "var(--track-hr)", TECHNICAL: "var(--track-technical)", BEHAVIORAL: "var(--track-behavioral)",
  PROJECT: "var(--track-project)", KNOWLEDGE: "var(--track-study)",
};
export const TYPE_COLOR_BG: Record<InterviewType, string> = {
  HR: "var(--warning-bg)", TECHNICAL: "var(--info-bg)", BEHAVIORAL: "var(--success-bg)", PROJECT: "var(--track-project-bg)",
};

// Session status — its own "feel": indigo = active, green = done, grey = discarded.
export type StatusKey = "IN_PROGRESS" | "COMPLETED" | "ABANDONED";
export const STATUS_LABEL: Record<string, string> = {
  IN_PROGRESS: "In progress", COMPLETED: "Completed", ABANDONED: "Discarded",
};
export const STATUS_COLOR: Record<string, { fg: string; bg: string }> = {
  IN_PROGRESS: { fg: "var(--info-text)", bg: "var(--info-bg)" },
  COMPLETED: { fg: "var(--success-text)", bg: "var(--success-bg)" },
  ABANDONED: { fg: "var(--muted)", bg: "var(--bg2)" },
};

// ── Benchmark track + stack (shared by the Readiness Check setup + Settings). ──
export const TRACKS: { key: InterviewTrack; icon: string; label: string; desc: string }[] = [
  { key: "BACKEND", icon: "⚙️", label: "Backend", desc: "APIs, databases, system design" },
  { key: "FRONTEND", icon: "🎨", label: "Frontend", desc: "React, JavaScript, UI, web" },
  { key: "FULLSTACK", icon: "🔗", label: "Full-Stack", desc: "Both frontend and backend" },
  { key: "DATA", icon: "📊", label: "Data / ML", desc: "SQL, statistics, Python, ML" },
  { key: "QA", icon: "🧪", label: "QA / Testing", desc: "Test design, automation" },
  { key: "DEVOPS", icon: "☁️", label: "DevOps / Cloud", desc: "CI/CD, infra" },
];
export const STACKS: Partial<Record<InterviewTrack, string[]>> = {
  BACKEND: ["Java / Spring", "Python", "Node.js", "C# / .NET", "Go", "Other"],
  FRONTEND: ["React", "Angular", "Vue", "Next.js", "Other"],
  FULLSTACK: ["Java + React", "MERN", "Python + React", "Other"],
  DATA: ["Python / pandas", "SQL", "R", "Other"],
  QA: ["Selenium", "Automation", "Manual", "Other"],
  DEVOPS: ["AWS", "Docker / K8s", "Azure", "Other"],
};
export const trackLabel = (t: InterviewTrack | null | undefined) => TRACKS.find((x) => x.key === t)?.label ?? "General";

// Quick-pick stack chips, role/track-dependent — with a mixed fallback for a general/unknown track.
// "Other" is dropped: free-text input now covers any stack.
const STACK_FALLBACK = ["Java / Spring", "MERN", "Python", "React", "SQL"];
export const stackChips = (t: InterviewTrack | null | undefined): string[] =>
  (t && STACKS[t] ? STACKS[t]! : STACK_FALLBACK).filter((s) => s !== "Other");

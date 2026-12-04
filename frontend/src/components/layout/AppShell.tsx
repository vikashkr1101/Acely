"use client";

import { useEffect, useState, type ReactNode } from "react";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { FiGrid, FiMic, FiUsers, FiTrendingUp, FiFileText, FiBarChart2, FiBookOpen, FiMessageSquare, FiUser, FiLogOut, FiMoreVertical, FiCalendar, FiMenu, FiX } from "react-icons/fi";
import { LuLightbulb } from "react-icons/lu";
import { api, clearToken, getToken, type User } from "@/lib/api";
import { ThemeToggle } from "@/components/ui/ThemeToggle";
import { BrandLockup } from "@/components/brand/BrandLockup";
import { demoHref, isDemoPath } from "@/lib/demo";
import styles from "./AppShell.module.css";

// Order: home, then the three ways to prepare, then the ways to measure, then help.
const NAV = [
  { href: "/dashboard", label: "Dashboard", short: "Dashboard", Icon: FiGrid, match: (p: string) => p === "/dashboard" },
  { href: "/upcoming", label: "Upcoming Interview", short: "Interview", Icon: FiCalendar, match: (p: string) => p.startsWith("/upcoming") },
  { href: "/study", label: "Study", short: "Study", Icon: FiBookOpen, match: (p: string) => p.startsWith("/study") },
  { href: "/resume", label: "Resume", short: "Resume", Icon: FiFileText, match: (p: string) => p.startsWith("/resume") },
  { href: "/mock/new", label: "Practice", short: "Practice", Icon: FiMic, match: (p: string) => p === "/mock/new" },
  { href: "/mock/interview", label: "Mock Interview", short: "Mock", Icon: FiUsers, match: (p: string) => p === "/mock/interview" },
  { href: "/journey", label: "Journey", short: "Journey", Icon: FiTrendingUp, match: (p: string) => p.startsWith("/journey") },
  { href: "/reports", label: "Reports", short: "Reports", Icon: FiBarChart2, match: (p: string) => p.startsWith("/reports") },
  { href: "/prep", label: "Prep tips", short: "Prep", Icon: LuLightbulb, match: (p: string) => p.startsWith("/prep") },
  { href: "/feedback", label: "Feedback", short: "Feedback", Icon: FiMessageSquare, match: (p: string) => p.startsWith("/feedback") },
];
// Phone: one menu, opened from the button at the top right. It lists every tab in the same groups as
// the order above, so nothing is hidden behind a second level and no space is taken at the bottom.
const pick = (hrefs: string[]) => hrefs.map((h) => NAV.find((n) => n.href === h)!);
// Four groups, divided by a line: home, the ways to prepare, the ways to measure, and help.
const GROUPS: { key: string; items: typeof NAV }[] = [
  { key: "home", items: pick(["/dashboard", "/upcoming"]) },
  { key: "prepare", items: pick(["/study", "/resume", "/mock/new"]) },
  { key: "measure", items: pick(["/mock/interview", "/journey", "/reports"]) },
  { key: "help", items: pick(["/prep", "/feedback"]) },
];
/** What the phone's menu button shows: the page you are on, with its icon where it has one. */
function currentPage(path: string): { label: string; Icon?: (typeof NAV)[number]["Icon"] } {
  const tab = NAV.find((n) => n.match(path));
  if (tab) return { label: tab.label, Icon: tab.Icon };
  if (path.startsWith("/mock/checkpoint")) return { label: "Readiness Check", Icon: FiTrendingUp };
  if (path.startsWith("/mock/")) return { label: "Interview", Icon: FiMic };
  if (path.startsWith("/profile")) return { label: "Profile", Icon: FiUser };
  if (path.startsWith("/admin")) return { label: "Admin" };
  return { label: "Menu" };
}

export function AppShell({ children, bleed = false }: { children: ReactNode; bleed?: boolean }) {
  const rawPath = usePathname();
  const router = useRouter();
  // Demo: the same shell under /demo/* — links point at their /demo twins, active-state ignores the prefix.
  const demo = isDemoPath(rawPath);
  const pathname = demo ? rawPath.replace(/^\/demo/, "") || "/dashboard" : rawPath;
  const h = (href: string) => (demo ? demoHref(href) : href);
  const [user, setUser] = useState<User | null>(null);
  const [menuOpen, setMenuOpen] = useState(false);

  useEffect(() => {
    if (!getToken()) {
      router.replace("/login");
      return;
    }
    let active = true;
    let timer: ReturnType<typeof setTimeout>;
    let retryDelay = 2000;
    function loadAccount() {
      api.me().then((account) => {
        if (active) setUser(account);
      }).catch((error) => {
        if (!active) return;
        if (error.status === 401) {
          clearToken();
          router.replace("/login");
          return;
        }
        timer = setTimeout(loadAccount, retryDelay);
        retryDelay = Math.min(retryDelay * 2, 60000);
      });
    }
    loadAccount();
    return () => { active = false; clearTimeout(timer); };
  }, [router]);

  // Close the account / More menu on outside click or Escape. Both the desktop footer kebab and the
  // mobile ⋮ tag their region with data-acct-menu, so one handler covers whichever bar is visible.
  useEffect(() => {
    if (!menuOpen) return;
    function onDown(e: MouseEvent) {
      const t = e.target as HTMLElement | null;
      if (t && t.closest && t.closest("[data-acct-menu]")) return;
      setMenuOpen(false);
    }
    function onKey(e: KeyboardEvent) {
      if (e.key === "Escape") setMenuOpen(false);
    }
    document.addEventListener("mousedown", onDown);
    document.addEventListener("keydown", onKey);
    return () => {
      document.removeEventListener("mousedown", onDown);
      document.removeEventListener("keydown", onKey);
    };
  }, [menuOpen]);

  const here = currentPage(pathname);

  function logout() {
    if (demo) { router.push("/"); return; } // "Exit demo" — never touches a real session
    clearToken();
    router.replace("/login");
  }

  return (
    <div className="app-shell">
      {/* ── Desktop sidebar ── */}
      <aside className="sidebar">
        <Link href={h("/dashboard")} className="side-brand" aria-label="Acely dashboard">
          <BrandLockup />
        </Link>

        <nav className="side-nav">
          {NAV.map(({ href, label, Icon, match }) => (
            <Link key={href} href={h(href)} className={`side-link${match(pathname) ? " active" : ""}`}>
              <Icon className="ic" /> <span className="side-word">{label}</span>
            </Link>
          ))}
        </nav>

        <div className="side-spacer" />

        <div className="side-user" data-acct-menu>
          <Link href="/profile" className="side-avatar" aria-label="Profile" title="Profile">{user?.name?.[0]?.toUpperCase() ?? "…"}</Link>
          <Link href="/profile" className="side-name side-word">{user?.name ?? ""}</Link>
          <button
            className={`side-kebab${menuOpen ? " on" : ""}`}
            onClick={() => setMenuOpen((o) => !o)}
            aria-label="Account menu"
            aria-haspopup="menu"
            aria-expanded={menuOpen}
            title="More"
          >
            <FiMoreVertical />
          </button>

          {menuOpen && (
            <div className="side-menu" role="menu">
              <ThemeToggle className="side-mi" showLabel />
              <Link href="/profile" className="side-mi" role="menuitem" onClick={() => setMenuOpen(false)}>
                <span className="mic"><FiUser /></span> Profile
              </Link>
              <div className="side-msep" />
              <button className="side-mi danger" role="menuitem" onClick={logout}>
                <span className="mic"><FiLogOut /></span> {demo ? "Exit demo" : "Sign out"}
              </button>
            </div>
          )}
        </div>
      </aside>

      {/* ── Phone top bar: logo · the page you are on · menu button. The menu hangs from the button. ── */}
      <header className="mtop">
        <Link href={h("/dashboard")} className="mtop-logo" onClick={() => setMenuOpen(false)}>
          <span className="mk">A</span>
          <span>Ace<span className="grad-text">ly</span></span>
        </Link>
        {/* One control: the tab you are on and the menu button, joined. Tap anywhere on it. */}
        <button
          className={`${styles.pill}${menuOpen ? " " + styles.open : ""}${here.label.length > 12 ? " " + styles.long : ""}`}
          onClick={() => setMenuOpen((o) => !o)}
          data-acct-menu
          aria-label={menuOpen ? "Close menu" : `${here.label}. Open menu`}
          aria-haspopup="menu"
          aria-expanded={menuOpen}
        >
          {here.Icon && <here.Icon className={styles.pillIcon} aria-hidden="true" />}
          <span className={styles.pillName}>{here.label}</span>
          {menuOpen ? <FiX className={styles.pillBurger} aria-hidden="true" /> : <FiMenu className={styles.pillBurger} aria-hidden="true" />}
        </button>
        {menuOpen && (
          <div className={styles.sheet} role="menu" data-acct-menu>
            {GROUPS.map((g, i) => (
              <div key={g.key} className={styles.group}>
                {g.items.map(({ href, label, Icon, match }) => (
                  <Link key={href} href={h(href)} role="menuitem" aria-current={match(pathname) ? "page" : undefined}
                    className={`side-mi ${styles.item}${match(pathname) ? " " + styles.current : ""}`} onClick={() => setMenuOpen(false)}>
                    <span className="mic"><Icon /></span> {label}
                  </Link>
                ))}
                {i < GROUPS.length - 1 && <div className="side-msep" />}
              </div>
            ))}
            <div className="side-msep" />
            <ThemeToggle className="side-mi" showLabel />
            <Link href="/profile" className="side-mi" role="menuitem" onClick={() => setMenuOpen(false)}>
              <span className="mic"><FiUser /></span> {user?.name ? `Profile · ${user.name}` : "Profile"}
            </Link>
            <button className="side-mi danger" role="menuitem" onClick={logout}>
              <span className="mic"><FiLogOut /></span> {demo ? "Exit demo" : "Sign out"}
            </button>
          </div>
        )}
      </header>
      {menuOpen && <div className={styles.scrim} aria-hidden="true" />}

      <main className={`app-main ${styles.main}${bleed ? " bleed" : ""}`}>
        {bleed ? children : <div className="app-inner">{children}</div>}
      </main>
    </div>
  );
}

import Link from "next/link";
import { FiPlayCircle } from "react-icons/fi";

/** Header and footer for the public content pages (no sign-in needed). */
export function PublicShell({ children }: { children: React.ReactNode }) {
  return (
    <div className="lp">
      <header className="nav">
        <div className="nav-inner">
          <Link href="/" className="logo">
            <span className="mk">A</span>
            <span>Ace<span className="grad-text">ly</span></span>
          </Link>
          <nav className="nav-links" aria-label="Main navigation">
            <Link href="/interview-questions">Interview questions</Link>
            <Link href="/interview-tips">Interview tips</Link>
            <Link href="/about">About</Link>
            <Link href="/login" className="nav-login">Log in</Link>
          </nav>
          <div style={{ display: "flex", alignItems: "center", gap: 8 }}>
            <Link href="/demo" className="btn o sm"><FiPlayCircle aria-hidden="true" /> Demo</Link>
            <Link href="/signup" className="btn sm">Sign up free</Link>
          </div>
        </div>
      </header>
      {children}
      <footer className="footer">
        <nav className="lp-foot" aria-label="Footer navigation">
          <Link href="/">Home</Link>
          <Link href="/interview-questions">Interview questions</Link>
          <Link href="/interview-tips">Interview tips</Link>
          <Link href="/demo">Demo</Link>
          <Link href="/about">About</Link>
          <Link href="/login">Log in</Link>
        </nav>
        Acely © 2026
      </footer>
    </div>
  );
}

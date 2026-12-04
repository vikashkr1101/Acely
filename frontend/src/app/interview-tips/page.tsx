import type { Metadata } from "next";
import Link from "next/link";
import { FiPlayCircle } from "react-icons/fi";
import { PrepGuides } from "@/components/prep/PrepGuides";

// The public copy of the in-app Prep tips. Same guides, readable without an account, so people
// searching for how to answer a question can find them.
const TITLE = "Interview tips for freshers: how to answer the questions everyone gets";
const DESC =
  "Free guides for fresher interviews: tell me about yourself, HR questions, resume questions, CS fundamentals (DBMS, OS, CN, OOP), STAR answers, 2, 5 and 10 mark answers, and an interview-day checklist.";

export const metadata: Metadata = {
  title: "Interview tips for freshers",
  description: DESC,
  alternates: { canonical: "/interview-tips" },
  openGraph: { type: "article", url: "https://acely.in/interview-tips", siteName: "Acely", title: TITLE, description: DESC },
  twitter: { card: "summary_large_image", title: TITLE, description: DESC },
};

export default function InterviewTips() {
  return (
    <div className="lp">
      <header className="nav">
        <div className="nav-inner">
          <Link href="/" className="logo">
            <span className="mk">A</span>
            <span>Ace<span className="grad-text">ly</span></span>
          </Link>
          <nav className="nav-links">
            <Link href="/">Home</Link>
            <Link href="/about">About</Link>
            <Link href="/login" className="nav-login">Log in</Link>
          </nav>
          <div style={{ display: "flex", alignItems: "center", gap: 8 }}>
            <Link href="/demo" className="btn o sm"><FiPlayCircle aria-hidden="true" /> Demo</Link>
            <Link href="/signup" className="btn sm">Sign up free</Link>
          </div>
        </div>
      </header>

      <main className="wrap" style={{ maxWidth: 860, paddingTop: 40, paddingBottom: 60 }}>
        <span className="lp-kick">Interview tips</span>
        <h1 style={{ fontSize: 32, fontWeight: 800, letterSpacing: "-0.02em", lineHeight: 1.18, margin: "10px 0 12px" }}>
          How to answer the interview questions everyone gets
        </h1>
        <p className="lp-sub" style={{ marginTop: 0 }}>
          Short, honest guides for students and freshers. Each one gives you a structure you can use and a
          real example. When you want to try one out loud, Acely will ask you the questions and tell you
          how your answer landed. It is free.
        </p>
        <p className="lp-sub" style={{ marginTop: 12 }}>
          Looking for the questions themselves? See{" "}
          <Link href="/interview-questions" className="grad-text">interview questions by subject and round →</Link>
        </p>
        <PrepGuides mode="public" />
        <section className="lp-close" style={{ paddingBottom: 20 }}>
          <h2>Reading helps. Answering out loud is what changes the interview.</h2>
          <div className="cta" style={{ justifyContent: "center" }}>
            <Link href="/signup" className="btn">Practise these free →</Link>
            <Link href="/demo" className="btn o"><FiPlayCircle aria-hidden="true" /> Explore the demo</Link>
          </div>
        </section>
      </main>

      <footer className="footer">
        <span className="lp-foot">
          <Link href="/">Home</Link>
          <Link href="/demo">Demo</Link>
          <Link href="/about">About</Link>
          <Link href="/login">Log in</Link>
        </span>
        Acely © 2026
      </footer>
    </div>
  );
}

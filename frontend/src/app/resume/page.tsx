"use client";

import { useEffect, useRef, useState } from "react";
import { useRouter } from "next/navigation";
import Link from "next/link";
import { FiUploadCloud, FiRefreshCw, FiTrash2, FiShield, FiChevronRight } from "react-icons/fi";
import { AppShell } from "@/components/layout/AppShell";
import { PageHeader } from "@/components/layout/PageHeader";
import { Loader } from "@/components/ui/Loader";
import { LoadError } from "@/components/ui/LoadError";
import { MockGenLoader } from "@/components/mock/MockGenLoader";
import { isAiBusy, api, getToken, type ClaimKind, type ClaimStatus, type ResumeClaim, type ResumeMap } from "@/lib/api";
import { ConfirmDialog } from "@/components/ui/ConfirmDialog";
import { AiBusyDialog } from "@/components/ui/AiBusyDialog";
import { isDemoBlocked } from "@/lib/demo";
import s from "./resume.module.css";

const KINDS: { key: ClaimKind; label: string; icon: string }[] = [
  { key: "PROJECT", label: "Projects", icon: "📂" },
  { key: "SKILL", label: "Skills", icon: "🛠️" },
  { key: "EXPERIENCE", label: "Experience", icon: "💼" },
  { key: "ACHIEVEMENT", label: "Achievements", icon: "🏆" },
];

const STATUS: Record<ClaimStatus, { label: string; cls: string; cta: string }> = {
  DEFENDED: { label: "Strong", cls: s.defended, cta: "Ask me again" },
  SHAKY: { label: "Needs work", cls: s.shaky, cta: "Practise this" },
  AT_RISK: { label: "Weak", cls: s.risk, cta: "Practise this" },
  UNTESTED: { label: "Not asked yet", cls: s.untested, cta: "Ask me about this" },
};

function fmtDate(iso: string | null) {
  return iso ? new Date(iso).toLocaleDateString(undefined, { day: "numeric", month: "short" }) : "";
}

export default function ResumePage() {
  const router = useRouter();
  const fileRef = useRef<HTMLInputElement>(null);
  const startingRef = useRef(false);
  const [resume, setResume] = useState<ResumeMap | null>(null);
  const [loading, setLoading] = useState(true);
  const [failed, setFailed] = useState(false);
  const [reading, setReading] = useState(false);
  const [pasteOpen, setPasteOpen] = useState(false);
  const [pasteText, setPasteText] = useState("");
  const [dragOver, setDragOver] = useState(false);
  const [replacing, setReplacing] = useState(false);
  const [error, setError] = useState("");
  const [starting, setStarting] = useState<null | "round" | "claim">(null);
  const [confirming, setConfirming] = useState(false);
  const [removing, setRemoving] = useState(false);

  useEffect(() => {
    if (!getToken()) {
      router.replace("/login");
      return;
    }
    api.resume().then(setResume).catch(() => setFailed(true)).finally(() => setLoading(false));
  }, [router]);

  async function upload(input: { file?: File; text?: string }) {
    setError("");
    setReading(true);
    try {
      setResume(await api.uploadResume(input));
      setPasteOpen(false);
      setPasteText("");
      setReplacing(false);
    } catch (e) {
      setError(e instanceof Error ? e.message : "Couldn't read that file.");
    } finally {
      setReading(false);
      if (fileRef.current) fileRef.current.value = "";
    }
  }
  async function remap() {
    setError("");
    setReading(true);
    try {
      setResume(await api.remapResume());
    } catch (e) {
      setError(e instanceof Error ? e.message : "Couldn’t read your resume. Try again.");
    } finally {
      setReading(false);
    }
  }
  async function remove() {
    setConfirming(false);
    setRemoving(true);
    try {
      await api.deleteResume();
      setResume({ present: false, fileName: null, role: null, updatedAt: null, mapped: false, defended: 0, shaky: 0, atRisk: 0, untested: 0, claims: [], nextRound: [] });
    } catch (e) {
      setError(e instanceof Error ? e.message : "Couldn’t remove your resume. Try again.");
    } finally {
      setRemoving(false);
    }
  }
  // Every AI provider was busy when starting: remember what they were starting, and ask.
  const [aiBusy, setAiBusy] = useState<{ claim?: ResumeClaim } | null>(null);

  const [hiding, setHiding] = useState<string | null>(null);
  async function setHidden(c: ResumeClaim, hidden: boolean) {
    if (hiding) return;
    setHiding(c.id);
    setError("");
    try {
      setResume(await api.setClaimHidden(c.id, hidden));
    } catch (e) {
      if (!isDemoBlocked(e)) setError(e instanceof Error ? e.message : "Couldn't change that. Please try again.");
    } finally {
      setHiding(null);
    }
  }

  async function defend(claim?: ResumeClaim, allowStandard = false) {
    if (startingRef.current || removing) return;
    setAiBusy(null);
    startingRef.current = true;
    setError("");
    setStarting(claim ? "claim" : "round");
    try {
      const session = await api.defendResume(claim?.id, allowStandard);
      router.push(`/mock/${session.id}`);
    } catch (e) {
      startingRef.current = false;
      setStarting(null);
      if (isAiBusy(e)) { setAiBusy({ claim }); return; }
      setError(e instanceof Error ? e.message : "Couldn’t start the round. Try again.");
    }
  }

  if (starting) {
    return (
      <MockGenLoader
        title={starting === "claim" ? "Preparing questions on this line…" : "Preparing questions from your resume…"}
        steps={["Reading your resume", "Picking the lines to ask about", "Writing the questions an interviewer would ask"]}
      />
    );
  }

  const uploader = (
    <>
      <input ref={fileRef} type="file" accept=".pdf,.docx,.txt,.md" hidden onChange={(e) => { const f = e.target.files?.[0]; if (f) upload({ file: f }); }} />
      <div
        className={`${s.drop}${dragOver ? " " + s.over : ""}`}
        onDragOver={(e) => { e.preventDefault(); setDragOver(true); }}
        onDragLeave={() => setDragOver(false)}
        onDrop={(e) => { e.preventDefault(); setDragOver(false); const f = e.dataTransfer.files?.[0]; if (f) upload({ file: f }); }}
      >
        <FiUploadCloud className={s.dropIc} />
        <b>Drop your resume here</b>
        <p>PDF, Word or text · up to 5 MB</p>
        <div className={s.dropActions}>
          <button className="btn" onClick={() => fileRef.current?.click()}>Choose a file</button>
          <button className="btn o" onClick={() => setPasteOpen((o) => !o)}>{pasteOpen ? "Close" : "Paste text instead"}</button>
        </div>
      </div>
      {pasteOpen && (
        <div className={s.paste}>
          <textarea className={s.input} rows={8} value={pasteText} onChange={(e) => setPasteText(e.target.value)} placeholder="Paste the text of your resume here…" />
          <button className="btn sm" disabled={pasteText.trim().length < 150 /* same minimum as the server (ResumeService.MIN_CHARS) */} onClick={() => upload({ text: pasteText })}>Read my resume</button>
        </div>
      )}
      <p className={s.privacy}><FiShield /> We keep only the text, never the file. Common contact details (email, phone number, links) are removed before your resume is saved or sent to the AI.</p>
    </>
  );

  const shown = resume ? resume.claims.filter((c) => !c.hidden) : [];
  const hiddenOnes = resume ? resume.claims.filter((c) => c.hidden) : [];
  const total = shown.length;
  // What "Start a resume round" will ask about, and why each line was picked.
  const WHY: Record<string, string> = { UNTESTED: "not asked yet", AT_RISK: "weak", SHAKY: "needs work", DEFENDED: "to keep it fresh" };
  const nextUp = resume ? (resume.nextRound ?? []).map((id) => shown.find((c) => c.id === id)).filter((c): c is ResumeClaim => !!c) : [];
  const pct = (n: number) => (total ? `${(n / total) * 100}%` : "0%");

  return (
    <AppShell>
      <div className={s.page}>
        <PageHeader
          eyebrow="Resume"
          title="Practise answering questions about your resume"
          subtitle="Interviewers pick a line from your resume and ask you to explain it. Upload yours and practise on the projects, skills and experience an interviewer is most likely to ask about."
        />

        {loading ? (
          <Loader label="Loading your resume…" />
        ) : failed ? (
          <LoadError what="your resume" />
        ) : reading ? (
          <div className={s.card}>
            <div className={s.readingBox}>
              <span className="loader-spin" />
              <b>Reading your resume…</b>
              <p>Finding the projects, skills and results an interviewer would ask about. This can take up to a minute.</p>
            </div>
          </div>
        ) : !resume?.present ? (
          <div className={s.emptyGrid}>
            <div className={s.card}>
              {uploader}
              {error && <p className="auth-error" style={{ marginTop: 12 }}>{error}</p>}
            </div>
            <div className={s.card}>
              <div className={s.howK}>How it works</div>
              <ol className={s.how}>
                <li><b>1</b><span><strong>We pick out the highlights.</strong> The main projects, skills, jobs and results on your resume (up to 14) each become one line here.</span></li>
                <li><b>2</b><span><strong>You get asked about it.</strong> “How did you use Redis to make search faster?”</span></li>
                <li><b>3</b><span><strong>You see where you stand.</strong> A line turns green when you explain it well, and amber or red when you need more practice.</span></li>
              </ol>
            </div>
          </div>
        ) : (
          <>
            {/* ── Overview ── */}
            <div className={s.card} data-tour="resume-map">
              <div className={s.top}>
                <div className={s.topText}>
                  <div className={s.role}>{resume.role ?? "Your resume"}</div>
                  <div className={s.file}>{resume.fileName}{resume.updatedAt ? ` · updated ${fmtDate(resume.updatedAt)}` : ""}</div>
                </div>
                <div className={s.topActions}>
                  <button className="btn o sm" disabled={removing} onClick={() => setReplacing((r) => !r)}><FiRefreshCw /> {replacing ? "Cancel" : "Replace"}</button>
                  <button className={`btn o sm ${s.danger}`} disabled={removing} onClick={() => setConfirming(true)} aria-label="Remove resume"><FiTrash2 />{removing ? " Removing…" : ""}</button>
                </div>
              </div>

              {replacing && <div className={s.replace}>{uploader}</div>}

              {resume.mapped && total > 0 ? (
                <>
                  <div className={s.bar} role="img" aria-label={`${resume.defended} strong, ${resume.shaky} need work, ${resume.atRisk} weak, ${resume.untested} not asked yet`}>
                    <i className={s.defended} style={{ width: pct(resume.defended) }} />
                    <i className={s.shaky} style={{ width: pct(resume.shaky) }} />
                    <i className={s.risk} style={{ width: pct(resume.atRisk) }} />
                    <i className={s.untested} style={{ width: pct(resume.untested) }} />
                  </div>
                  <div className={s.stats}>
                    <div className={`${s.stat} ${s.defended}`}><b>{resume.defended}</b><span>Strong</span></div>
                    <div className={`${s.stat} ${s.shaky}`}><b>{resume.shaky}</b><span>Need work</span></div>
                    <div className={`${s.stat} ${s.risk}`}><b>{resume.atRisk}</b><span>Weak</span></div>
                    <div className={`${s.stat} ${s.untested}`}><b>{resume.untested}</b><span>Not asked yet</span></div>
                  </div>
                  <div className={s.cta}>
                    <div>
                      <b>{resume.defended === total ? "You can explain every line. Keep it fresh." : "Practise the lines you haven't nailed yet"}</b>
                      <p>Up to five questions on the lines you&apos;re weakest on or haven&apos;t been asked about. You get a score and feedback after each answer. Uses one of your monthly sessions.</p>
                    </div>
                    <button className="btn" disabled={removing || total === 0} onClick={() => defend()}>Start a resume round →</button>
                  </div>
                  {nextUp.length > 0 && (
                    <div className={s.next} data-next-round>
                      <b>This round will ask about</b>
                      <ul>
                        {nextUp.map((c) => (
                          <li key={c.id}>{c.label} <em>{WHY[c.status]}{c.score != null ? ` · ${c.score}` : ""}</em></li>
                        ))}
                      </ul>
                    </div>
                  )}
                </>
              ) : (
                <div className={s.unmapped}>
                  <b>Your resume is saved, but we couldn&apos;t read it into claims yet.</b>
                  <p>Your resume is saved. Try reading it again in a moment.</p>
                  <button className="btn sm" onClick={remap}>Read my resume again</button>
                </div>
              )}
              {error && <p className="auth-error" style={{ marginTop: 12 }}>{error}</p>}
            </div>

            {/* ── The map ── */}
            {resume.mapped && KINDS.map((k) => {
              const claims = shown.filter((c) => c.kind === k.key);
              if (claims.length === 0) return null;
              return (
                <section key={k.key} className={s.group}>
                  <h2 className={s.groupH}><span>{k.icon}</span> {k.label} <em>{claims.length}</em></h2>
                  <div className={s.claims}>
                    {claims.map((c) => {
                      const st = STATUS[c.status];
                      return (
                        <div key={c.id} className={`${s.claim} ${st.cls}`}>
                          <div className={s.claimMain}>
                            <div className={s.claimHead}>
                              <b>{c.label}</b>
                              <span className={s.badge}>{st.label}{c.score != null ? ` · ${c.score}` : ""}</span>
                            </div>
                            <p>{c.detail}</p>
                            {c.sessionId && c.testedAt && (
                              <Link href={`/reports/${c.sessionId}`} className={s.last}>View your answer from {fmtDate(c.testedAt)} <FiChevronRight /></Link>
                            )}
                          </div>
                          <div className={s.claimActs}>
                            <button className={`btn o sm ${s.claimBtn}`} disabled={removing} onClick={() => defend(c)}>{st.cta}</button>
                            <button className={s.hide} disabled={removing || hiding === c.id} onClick={() => setHidden(c, true)} aria-label={`Don't ask me about ${c.label}`}>{hiding === c.id ? "Hiding…" : "Don't ask about this"}</button>
                          </div>
                        </div>
                      );
                    })}
                  </div>
                </section>
              );
            })}

            {hiddenOnes.length > 0 && (
              <section className={s.group}>
                <h2 className={s.groupH}><span>🙈</span> Hidden <em>{hiddenOnes.length}</em></h2>
                <p className={s.hiddenNote}>You won&apos;t be asked about these, here or in Practice and Mock Interview.</p>
                <div className={s.claims}>
                  {hiddenOnes.map((c) => (
                    <div key={c.id} className={`${s.claim} ${s.untested} ${s.isHidden}`}>
                      <div className={s.claimMain}>
                        <div className={s.claimHead}><b>{c.label}</b></div>
                        <p>{c.detail}</p>
                      </div>
                      <button className={`btn o sm ${s.claimBtn}`} disabled={removing || hiding === c.id} onClick={() => setHidden(c, false)}>{hiding === c.id ? "Showing…" : "Ask about this again"}</button>
                    </div>
                  ))}
                </div>
              </section>
            )}

            {resume.mapped && (
              <p className={s.tip}>You can use your resume in <Link href="/mock/new">Practice</Link> and <Link href="/mock/interview">Mock Interview</Link> too. Select it during setup to get questions about your projects and skills.</p>
            )}
          </>
        )}
      </div>
      <AiBusyDialog
        open={!!aiBusy}
        readyMade={aiBusy?.claim ? `about “${aiBusy.claim.label}”` : "about the lines of your resume"}
        onRetry={() => void defend(aiBusy?.claim, false)}
        onReadyMade={() => void defend(aiBusy?.claim, true)}
        onClose={() => setAiBusy(null)}
      />
      <ConfirmDialog
        open={confirming}
        title="Remove your resume?"
        body="Your resume, its lines and your progress on them will be deleted. Your past reports stay, but they will no longer show which resume line each question was about."
        confirmLabel="Remove resume"
        onConfirm={remove}
        onCancel={() => setConfirming(false)}
      />
    </AppShell>
  );
}

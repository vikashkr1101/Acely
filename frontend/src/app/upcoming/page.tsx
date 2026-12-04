"use client";

import { useEffect, useRef, useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { FiCheck, FiChevronRight, FiCopy, FiPlus } from "react-icons/fi";
import { AppShell } from "@/components/layout/AppShell";
import { PageHeader } from "@/components/layout/PageHeader";
import { MockGenLoader } from "@/components/mock/MockGenLoader";
import { Loader } from "@/components/ui/Loader";
import { AiBusyDialog } from "@/components/ui/AiBusyDialog";
import { api, getToken, isAiBusy, type PlanStep, type PlanSummary, type ResumeMap, type UpcomingPlan } from "@/lib/api";
import { scoreColor } from "@/lib/score";
import s from "./upcoming.module.css";

// When the interview is. A later one gets a fuller plan from the same analysis.
const WHEN: { days: number; label: string; note: string }[] = [
  { days: 0, label: "Today", note: "The essentials: your introduction and the most likely questions." },
  { days: 1, label: "Tomorrow", note: "The full plan: introduction, your resume, the job, and the HR round." },
  { days: 3, label: "In a few days", note: "The full plan, a deeper round, and longer practice to fit in." },
  { days: 7, label: "Next week or later", note: "The full plan, a deeper round, and longer practice to fit in." },
];
const KIND: Record<string, string> = { RESUME: "From your resume", JOB: "From the job", HR: "HR" };
const CHECKLIST = [
  "Read the job description once more and pick three things you match.",
  "Say your introduction out loud twice.",
  "Re-read your own resume, line by line.",
  "Keep two questions ready to ask them.",
  "For a video call: test your camera, microphone and internet.",
  "Sleep. A rested answer beats one more hour of revision.",
];

export default function UpcomingInterviewPage() {
  const router = useRouter();
  const [loading, setLoading] = useState(true);
  const [list, setList] = useState<PlanSummary[]>([]);
  const [plan, setPlan] = useState<UpcomingPlan | null>(null);
  const [resume, setResume] = useState<ResumeMap | null>(null);
  const [composing, setComposing] = useState(false);
  const [error, setError] = useState("");

  // the form
  const [role, setRole] = useState("");
  const [company, setCompany] = useState("");
  const [jd, setJd] = useState("");
  const [days, setDays] = useState(1);
  const [useResume, setUseResume] = useState(true);
  const [creating, setCreating] = useState(false);
  const [aiBusy, setAiBusy] = useState(false);
  const creatingRef = useRef(false);

  // the plan
  const [opening, setOpening] = useState<string | null>(null);
  const openingRef = useRef(false);
  const [moving, setMoving] = useState(false);
  const [copied, setCopied] = useState(false);

  const [resumeState, setResumeState] = useState<"loading" | "ready" | "failed" | "skip">("loading");
  function loadResume() {
    setResumeState("loading");
    api.resume().then((r) => { setResume(r); setResumeState("ready"); }).catch(() => setResumeState("failed"));
  }

  useEffect(() => {
    if (!getToken()) {
      router.replace("/login");
      return;
    }
    loadResume();
    api.plans()
      .then(async (ps) => {
        setList(ps);
        if (ps.length > 0) setPlan(await api.plan(ps[0].id));
      })
      .catch(() => setError("We couldn't load your plans. Please refresh."))
      .finally(() => setLoading(false));
  }, [router]);

  const hasResume = !!resume?.present && resume.claims.some((c) => !c.hidden);
  const canCreate = resumeState !== "loading" && resumeState !== "failed" && role.trim().length >= 2 && jd.trim().length >= 80;

  async function create(allowStandard = false) {
    if (!canCreate || creatingRef.current) return;
    creatingRef.current = true;
    setAiBusy(false);
    setError("");
    setCreating(true);
    try {
      const p = await api.createPlan({
        role: role.trim(), company: company.trim() || undefined, jd: jd.trim(), daysLeft: days,
        useResume: hasResume && useResume, allowStandard: allowStandard || undefined,
      });
      setPlan(p);
      setComposing(false);
      setList((previous) => [{ ...p, steps: p.steps.length, stepsDone: p.steps.filter((step) => step.status === "DONE").length }, ...previous.filter((item) => item.id !== p.id)]);
      window.scrollTo({ top: 0 });
    } catch (e) {
      if (isAiBusy(e)) setAiBusy(true);
      else setError(e instanceof Error ? e.message : "Couldn't build your plan. Please try again.");
    } finally {
      creatingRef.current = false;
      setCreating(false);
    }
  }

  async function openStep(step: PlanStep) {
    if (!plan || openingRef.current) return;
    openingRef.current = true;
    setOpening(step.key);
    setError("");
    try {
      const session = await api.startPlanStep(plan.id, step.key);
      router.push(`/mock/${session.id}`);
    } catch (e) {
      openingRef.current = false;
      setOpening(null);
      setError(e instanceof Error ? e.message : "Couldn't open that step. Please try again.");
    }
  }

  // "Build it again": ask the AI to write a plan that was made from ready-made questions. Free.
  const [rebuilding, setRebuilding] = useState(false);
  const [stillBusy, setStillBusy] = useState(false);
  const rebuildingRef = useRef(false);
  async function rebuild() {
    if (!plan || rebuildingRef.current) return;
    rebuildingRef.current = true;
    setRebuilding(true);
    setStillBusy(false);
    setError("");
    try {
      setPlan(await api.rebuildPlan(plan.id));
      window.scrollTo({ top: 0 });
    } catch (e) {
      if (isAiBusy(e)) setStillBusy(true);
      else setError(e instanceof Error ? e.message : "Couldn't build it again. Please try again.");
    } finally {
      rebuildingRef.current = false;
      setRebuilding(false);
    }
  }

  async function reschedule(d: number) {
    if (!plan || moving || d === plan.daysLeft) return;
    setMoving(true);
    setError("");
    try {
      setPlan(await api.reschedulePlan(plan.id, d));
    } catch (e) {
      setError(e instanceof Error ? e.message : "Couldn't change the date. Please try again.");
    } finally {
      setMoving(false);
    }
  }

  async function show(id: string) {
    setError("");
    try {
      setPlan(await api.plan(id));
      setComposing(false);
      window.scrollTo({ top: 0 });
    } catch (e) {
      setError(e instanceof Error ? e.message : "Couldn't open that plan.");
    }
  }

  if (creating || rebuilding) {
    return (
      <MockGenLoader
        title="Building your plan…"
        steps={["Reading the job description", "Comparing it with your resume", "Working out what they will ask", "Writing your plan"]}
      />
    );
  }

  const showForm = composing || (!loading && !plan);
  const nextStep = plan?.steps.find((x) => x.status !== "DONE") ?? null;
  const doneSteps = plan ? plan.steps.filter((x) => x.status === "DONE").length : 0;
  // Three different states that must not be confused: nothing answered, answered but waiting for a
  // score, and scored.
  const waitingNote = plan && plan.waiting > 0
    ? `${plan.waiting} answer${plan.waiting === 1 ? " is" : "s are"} saved and waiting to be scored. Open that step's results and tap Retry scoring.`
    : "";
  const readyLine = !plan ? ""
    : plan.answered === 0 && plan.waiting === 0 ? "Answer the first step to see it."
    : plan.answered === 0 ? waitingNote
    : `${plan.answered} of ${plan.total} likely questions answered · ${doneSteps} of ${plan.steps.length} steps done${waitingNote ? ". " + waitingNote : ""}`;

  return (
    <AppShell>
      <div className={s.page}>
        <PageHeader
          eyebrow="Upcoming Interview"
          title={showForm ? "Got an interview coming up?" : `${plan?.role ?? ""}${plan?.company ? ` at ${plan.company}` : ""}`}
          subtitle={showForm
            ? "Paste the job description and say when it is. Acely reads it with your resume, works out what they will ask, and gives you a plan you can start right away."
            : "Your plan for this interview. Work through the steps in order; each one is a short round of the questions you are most likely to get."}
          actions={!showForm && plan ? <button className="btn o sm" onClick={() => { setComposing(true); setError(""); }}><FiPlus /> New plan</button> : undefined}
        />

        {loading ? <Loader label="Loading your plan…" /> : showForm ? (
          <div className={s.form}>
            <div className={s.row2}>
              <label className="field" style={{ marginBottom: 0 }}>
                <span>Role you&apos;re interviewing for</span>
                <input value={role} maxLength={160} onChange={(e) => setRole(e.target.value)} placeholder="e.g. Junior Backend Engineer" />
              </label>
              <label className="field" style={{ marginBottom: 0 }}>
                <span>Company <em className={s.opt}>(optional)</em></span>
                <input value={company} maxLength={120} onChange={(e) => setCompany(e.target.value)} placeholder="e.g. PayNest" />
              </label>
            </div>

            <label className="field" style={{ marginBottom: 0 }}>
              <span>Job description</span>
              <textarea className={s.jd} rows={9} value={jd} maxLength={8000} onChange={(e) => setJd(e.target.value)}
                placeholder="Paste the job description here. No job description? Write a few lines on what the job involves and the skills they asked for." />
            </label>
            {jd.trim().length > 0 && jd.trim().length < 80 && <p className={s.fine}>A little more, please: a few lines on what the job involves.</p>}

            <div>
              <div className={s.label}>When is your interview?</div>
              <div className={s.chips}>
                {WHEN.map((w) => (
                  <button key={w.days} type="button" className={`${s.chip}${days === w.days ? " " + s.on : ""}`} aria-pressed={days === w.days} onClick={() => setDays(w.days)}>{w.label}</button>
                ))}
              </div>
              <p className={s.fine}>{WHEN.find((w) => w.days === days)?.note}</p>
            </div>

            <div className={s.resume}>
              {resumeState === "failed" ? <div role="alert">Could not load your resume. <button type="button" className="btn o sm" onClick={loadResume}>Retry</button> <button type="button" className="btn o sm" onClick={() => setResumeState("skip")}>Continue without resume</button></div>
                : resumeState === "loading" ? <span>Loading your resume…</span>
                : resumeState === "skip" ? <span>Continuing without a resume.</span> : hasResume ? (
                <label className={s.check}>
                  <input type="checkbox" checked={useResume} onChange={(e) => setUseResume(e.target.checked)} />
                  <span><b>Use my resume</b> ({resume?.role ?? "your resume"}). The plan will show where you match this job and ask about your own projects.</span>
                </label>
              ) : (
                <p><b>No resume yet.</b> With your resume the plan shows where you match this job and asks about your own projects. <Link href="/resume">Add your resume first</Link>, or carry on without it for a plan from the job description alone.</p>
              )}
            </div>

            {error && <p className="auth-error" style={{ margin: 0 }}>{error}</p>}
            <div className={s.submit}>
              <button className="btn" disabled={!canCreate} onClick={() => void create()}>Build my plan →</button>
              <span>Uses 2 of your monthly sessions. Every practice round inside the plan is then free.</span>
              {plan && <button className="btn o sm" onClick={() => { setComposing(false); setError(""); }}>Cancel</button>}
            </div>
          </div>
        ) : plan ? (
          <>
            {/* ── when + progress ── */}
            <div className={s.top}>
              <div>
                <div className={s.label}>Your interview is</div>
                <div className={s.chips}>
                  {WHEN.map((w) => (
                    <button key={w.days} className={`${s.chip}${plan.daysLeft === w.days ? " " + s.on : ""}`} aria-pressed={plan.daysLeft === w.days} disabled={moving} onClick={() => void reschedule(w.days)}>{w.label}</button>
                  ))}
                </div>
                <p className={s.fine}>Changing this re-cuts the same plan. It is free.</p>
              </div>
              <div className={s.ready} data-ready>
                <div className={s.readyNum} style={{ color: plan.average != null ? scoreColor(plan.average) : undefined }}>{plan.average ?? "-"}</div>
                <div>
                  <b>How ready you are for this job</b>
                  <span>{readyLine}</span>
                </div>
              </div>
            </div>

            {plan.readyMade && (
              <div className={s.note}>
                Our AI was busy when this plan was made, so it uses ready-made questions and has no reading of the job.{" "}
                <button className={s.linkBtn} onClick={() => void rebuild()}>Build it again</button> to get the full plan. It is free, and uses the job description you already gave.
                {stillBusy && <span role="status" style={{ display: "block", marginTop: 6 }}><b>Still busy.</b> Your plan is unchanged. Try again in a minute.</span>}
              </div>
            )}
            {!plan.usedResume && !plan.readyMade && (
              <div className={s.note}>This plan was made from the job description alone. <Link href="/resume">Add your resume</Link> and build a new plan to see where you match and get questions on your own projects.</div>
            )}
            {error && <p className="auth-error">{error}</p>}

            {/* ── the steps ── */}
            <h2 className={s.h2}>Your plan</h2>
            <div className={s.steps}>
              {plan.steps.map((st, i) => {
                const isNext = nextStep?.key === st.key;
                return (
                  <section key={st.key} className={`${s.step}${st.status === "DONE" ? " " + s.done : ""}${isNext ? " " + s.next : ""}`} data-step={st.key}>
                    <div className={s.stepHead}>
                      <span className={s.num}>{st.status === "DONE" ? <FiCheck /> : i + 1}</span>
                      <div className={s.stepText}>
                        <h3>{st.title}</h3>
                        <p>{st.why}</p>
                      </div>
                      <div className={s.stepActs}>
                        {st.status === "DONE" && st.score != null && <span className={s.score} style={{ color: scoreColor(st.score) }}>{st.score}</span>}
                        {st.status === "DONE" && st.unscored && <span className={s.wait}>Not scored yet</span>}
                        {st.status === "DONE" && st.sessionId && <Link href={`/reports/${st.sessionId}`} className="btn o sm">See results</Link>}
                        <button className={st.status === "DONE" ? "btn o sm" : "btn sm"} disabled={opening !== null} onClick={() => void openStep(st)}>
                          {opening === st.key ? "Opening…" : st.status === "DONE" ? "Do it again" : st.status === "IN_PROGRESS" ? "Continue →" : `Start · about ${st.minutes} min →`}
                        </button>
                      </div>
                    </div>
                    <ul className={s.qs}>
                      {st.questions.map((q) => (
                        <li key={q.text}>
                          <div className={s.qTop}>
                            <span className={s.kind}>{KIND[q.kind] ?? q.kind}{q.claimLabel ? ` · ${q.claimLabel}` : ""}</span>
                            {q.score != null && <span className={s.qScore} style={{ color: scoreColor(q.score) }}>{q.score}</span>}
                            {q.waiting && <span className={s.wait}>Saved, not scored yet</span>}
                          </div>
                          <p>{q.text}</p>
                          {q.covers && <details><summary>What a good answer covers</summary><p>{q.covers}</p></details>}
                        </li>
                      ))}
                    </ul>
                  </section>
                );
              })}
            </div>

            {plan.extras.length > 0 && (
              <>
                <h2 className={s.h2}>Also worth doing, with the time you have</h2>
                <div className={s.extras}>
                  {plan.extras.map((x) => (
                    <Link key={x.href} href={x.href} className={s.extra}><b>{x.title} <FiChevronRight /></b><span>{x.why} Uses one monthly session.</span></Link>
                  ))}
                </div>
              </>
            )}

            {/* ── what the plan is based on ── */}
            {plan.topics.length > 0 && (
              <>
                <h2 className={s.h2}>What you need to prepare</h2>
                <p className={s.lead}>These are the topics this job is most likely to ask about, most likely first. The steps above cover the top ones. To go deeper on any of them, practise it on its own.</p>
                <ol className={s.topics}>
                  {plan.topics.map((t) => (
                    <li key={t.name}>
                      <b>{t.name}</b><span>{t.why}</span>
                      <Link href={`/study?subject=${encodeURIComponent(t.name)}`} className={s.topicGo}>Practise this →</Link>
                    </li>
                  ))}
                </ol>
              </>
            )}

            {(plan.matches.length > 0 || plan.gaps.length > 0) && (
              <div className={s.fit}>
                {plan.matches.length > 0 && (
                  <div>
                    <h2 className={s.h2}>Where you match</h2>
                    <ul className={`${s.pairs} ${s.good}`}>
                      {plan.matches.map((m) => <li key={m.need}><b>{m.need}</b><span>{m.evidence}</span></li>)}
                    </ul>
                  </div>
                )}
                {plan.gaps.length > 0 && (
                  <div>
                    <h2 className={s.h2}>Where you don&apos;t yet, and what to say</h2>
                    <ul className={`${s.pairs} ${s.gap}`}>
                      {plan.gaps.map((g) => <li key={g.need}><b>{g.need}</b><span>{g.advice}</span></li>)}
                    </ul>
                  </div>
                )}
              </div>
            )}

            {plan.intro && (
              <>
                <h2 className={s.h2}>Your introduction for this job</h2>
                <div className={s.intro}>
                  <p>{plan.intro}</p>
                  <div className={s.introActs}>
                    <span>Make it sound like you, then practise it in step 1.</span>
                    <button className="btn o sm" onClick={() => { void navigator.clipboard?.writeText(plan.intro).then(() => { setCopied(true); setTimeout(() => setCopied(false), 1800); }); }}><FiCopy /> {copied ? "Copied" : "Copy"}</button>
                  </div>
                </div>
              </>
            )}

            <div className={s.fit}>
              {plan.askThem.length > 0 && (
                <div>
                  <h2 className={s.h2}>Questions to ask them</h2>
                  <ul className={s.plain}>{plan.askThem.map((a) => <li key={a}>{a}</li>)}</ul>
                </div>
              )}
              <div>
                <h2 className={s.h2}>The night before</h2>
                <ul className={s.plain}>{CHECKLIST.map((c) => <li key={c}>{c}</li>)}</ul>
              </div>
            </div>

            {list.length > 1 && (
              <>
                <h2 className={s.h2}>Your other plans</h2>
                <div className={s.extras}>
                  {list.filter((p) => p.id !== plan.id).map((p) => (
                    <button key={p.id} className={s.extra} onClick={() => void show(p.id)}>
                      <b>{p.role}{p.company ? ` at ${p.company}` : ""} <FiChevronRight /></b>
                      <span>{p.stepsDone} of {p.steps} steps done</span>
                    </button>
                  ))}
                </div>
              </>
            )}
          </>
        ) : null}
      </div>

      <AiBusyDialog
        open={aiBusy}
        readyMade={hasResume && useResume ? "about your own resume lines, plus common technical and HR questions. It won't include the reading of this job" : "that are commonly asked in technical and HR rounds. It won't include the reading of this job"}
        onRetry={() => void create(false)}
        onReadyMade={() => void create(true)}
        onClose={() => setAiBusy(false)}
      />
    </AppShell>
  );
}

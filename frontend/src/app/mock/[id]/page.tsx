"use client";

import { use, useEffect, useRef, useState } from "react";
import { useRouter } from "next/navigation";
import Link from "next/link";
import { api, getToken, type InterviewDto } from "@/lib/api";
import { useSpeechRecognition } from "@/hooks/useSpeechRecognition";
import { speak, stopSpeaking, computeDelivery } from "@/lib/speech";
import { scoreBand, verdictLabel } from "@/lib/score";

// ── Post-answer coaching (Practice) — band-keyed copy so tone matches the score honestly ──
const BAND_RING: Record<string, string> = { g: "#57e08a", a: "#f5b301", r: "#f0637a" };
const BAND_CHIP: Record<string, string> = { g: "Strong", a: "Getting there", r: "Needs structure" };
const BAND_REASSURE: Record<string, string> = {
  r: "Make the main point easier to follow by stating it first.",
  a: "State your main point first, then explain it with an example.",
  g: "Your main point and supporting details were easy to follow.",
};
const BAND_IMPRESS: Record<string, string> = {
  r: "Break your answer into shorter points so it’s easier to follow.",
  a: "A solid answer that a bit more structure would sharpen.",
  g: "Your reasoning was clear and well structured.",
};
// Generic, always-safe improvement cue per canonical axis (we don't have per-axis prose from the model).
const AXIS_TIP: Record<string, string> = {
  communication: "Finish each point before moving on.",
  technicalDepth: "Explain why you chose that approach.",
  relevance: "Answer the exact question first, then add supporting detail.",
  clarity: "Lead with your conclusion, then back it up.",
};
const AXES = [
  { key: "communication", label: "Communication" },
  { key: "technicalDepth", label: "Technical depth" },
  { key: "relevance", label: "Relevance" },
  { key: "clarity", label: "Clarity" },
] as const;

const TIPS = [
  "Structure it: the situation, what you did, and the result.",
  "Start with your strongest point and add supporting detail.",
  "It's fine to pause and think. Take your time.",
  "Give a specific example to support your point.",
  "Describe what changed after you took action.",
  "Keep it to a minute or two, then stop. Concise is confident.",
];

const KNOWLEDGE_TIPS = [
  "Say what it is first, then how it works, then one example.",
  "Explain the idea in your own words.",
  "Not sure? Say what you do know, and where your understanding stops.",
  "A small concrete example shows you really understand it.",
];
// Exam style: the length an answer of each size should be.
const MARKS_TIP: Record<number, string> = {
  2: "For 2 marks, state the definition or the key point in two or three sentences.",
  5: "For 5 marks, cover four or five points and include an example.",
  10: "For 10 marks, explain the concept and how it works, give an example, and discuss a comparison or limitation.",
};

/** Join text typed before switching to voice with what was then spoken. */
function joinAnswer(a: string, b: string) {
  return [a.trim(), b.trim()].filter(Boolean).join(" ");
}

function faceFor(v: number) {
  if (v <= 2) return "😌";
  if (v <= 4) return "🙂";
  if (v <= 6) return "😐";
  if (v <= 8) return "😟";
  return "😰";
}

export default function MockPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const router = useRouter();
  const voice = useSpeechRecognition();

  const [iv, setIv] = useState<InterviewDto | null>(null);
  const [idx, setIdx] = useState(0);
  const [answered, setAnswered] = useState(false);
  const [needNerves, setNeedNerves] = useState(false);
  const [nerveVal, setNerveVal] = useState(5);
  const [nerveSet, setNerveSet] = useState(false); // the user actually moved the slider
  // The strong example answer sits below the feedback; the pinned bar points at it until it is on screen.
  const exampleRef = useRef<HTMLDivElement>(null);
  const [exampleSeen, setExampleSeen] = useState(false);
  const [text, setText] = useState("");
  const [edited, setEdited] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [speaking, setSpeaking] = useState(false); // TTS is reading the question aloud → live orb + beats
  // How each answer is given: speaking by default, typing one tap away (and back). The choice carries to
  // the next question; browsers without speech recognition fall back to typing.
  const [inputMode, setInputMode] = useState<"voice" | "type">("voice");
  // Text typed before switching to voice — new speech is appended after it instead of replacing it.
  const [carry, setCarry] = useState("");
  const typeRef = useRef<HTMLTextAreaElement>(null);
  // Locked the instant an answer or "See my results" is sent, so two clicks in the same moment send one request.
  const sendingRef = useRef(false);
  // Retry scoring was tried and the AI is still busy.
  const [stillBusy, setStillBusy] = useState(false);
  // retry loop (Practice): re-answer the same question, keep the first score to show the delta
  const [retrying, setRetrying] = useState(false);
  const [firstScore, setFirstScore] = useState<number | null>(null);
  const [hasRetried, setHasRetried] = useState(false);
  // Post-answer coaching (Practice): the 4 canonical axes from the just-scored answer + example expand.
  const [axes, setAxes] = useState<{ communication: number; technicalDepth: number; relevance: number; clarity: number } | null>(null);
  const [showFull, setShowFull] = useState(false);
  // incremental end-of-interview scoring progress (avoids one long request → gateway timeout)
  const [scoring, setScoring] = useState<{ current: number; total: number } | null>(null);
  // end-of-interview: score in the background while the user rates the interview, then go to report
  const [scoreDone, setScoreDone] = useState(false);
  const [fbActed, setFbActed] = useState(false);
  const [fbRating, setFbRating] = useState(0);
  const [fbMsg, setFbMsg] = useState("");
  const [fbBusy, setFbBusy] = useState(false);

  useEffect(() => {
    if (!getToken()) {
      router.replace("/login");
      return;
    }
    api
      .getInterview(id)
      .then((data) => {
        if (data.status === "COMPLETED") {
          router.replace(`/reports/${id}`);
          return;
        }
        setIv(data);
        const first = data.questions.findIndex((q) => !q.answered);
        setIdx(first === -1 ? data.questions.length - 1 : first);
        // Every question already answered (the tab was closed before finishing): show the last one as
        // answered so "See my results" is right there, instead of asking for that answer again.
        if (first === -1 && data.questions.length > 0) setAnswered(true);
        const skipPref = typeof window !== "undefined" && localStorage.getItem("ppl_skip_nerves") === "1";
        setNeedNerves(data.questions.every((q) => !q.answered) && !skipPref);
      })
      .catch(() => setError("Could not load this interview."));
  }, [id, router]);

  const q = iv?.questions[idx];
  const isVoice = voice.supported && inputMode === "voice";
  const isInterview = iv?.scoringMode === "INTERVIEW"; // Mock Interview / Checkpoint — scored at the end
  const isCheckpoint = iv?.checkpoint ?? false;

  // Read a question aloud and drive the "speaking" state so the orb pulses + beats animate live.
  const readAloud = (t: string) =>
    speak(t, { onStart: () => setSpeaking(true), onEnd: () => setSpeaking(false) });

  // Dictate every question aloud (text & voice) when it appears; a Repeat button is always available.
  useEffect(() => {
    if (iv && q && !answered && !needNerves) readAloud(q.text);
    return () => {
      stopSpeaking();
      setSpeaking(false);
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [idx, answered, needNerves]);

  // Once scoring finished AND the user has rated/skipped, reveal the report.
  useEffect(() => {
    if (scoreDone && fbActed && iv) router.push(`/reports/${iv.id}`);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [scoreDone, fbActed]);

  // Keep the editable transcript in sync with live speech while recording.
  useEffect(() => {
    if (voice.listening) setEdited(joinAnswer(carry, voice.transcript));
  }, [voice.transcript, voice.listening, carry]);

  // Auto-scroll the live transcript so the newest words always stay in view.
  const transcriptRef = useRef<HTMLDivElement>(null);
  useEffect(() => {
    const el = transcriptRef.current;
    if (el && voice.listening) el.scrollTop = el.scrollHeight;
  }, [voice.transcript, voice.listening]);

  // Hide the "example answer is below" pointer once the example is actually in view.
  const exampleShown = answered && !retrying && !!axes;
  useEffect(() => {
    const el = exampleRef.current;
    if (!el || typeof IntersectionObserver === "undefined") return;
    const io = new IntersectionObserver(([e]) => setExampleSeen(e.isIntersecting), { threshold: 0.2 });
    io.observe(el);
    return () => { io.disconnect(); setExampleSeen(false); };
  }, [idx, exampleShown]);

  if (!iv) {
    return (
      <div className="iv">
        <div className="loader" style={{ minHeight: "100vh", color: "#b6b0e0" }}>
          {error ? (
            <div style={{ textAlign: "center" }}>
              <div className="loader-label" style={{ marginBottom: 14 }}>{error}</div>
              <Link href="/dashboard" className="iv-exit">← Back to dashboard</Link>
            </div>
          ) : (<><span className="loader-spin" /><span className="loader-label">Loading…</span></>)}
        </div>
      </div>
    );
  }

  // Incremental scoring progress + feedback overlap (interview/checkpoint end)
  if (scoring) {
    const pct = scoring.total ? Math.round((scoring.current / scoring.total) * 100) : 0;
    return (
      <div className="iv iv-scroll">
        <div className="iv-top"><span /><div className="iv-brand"><span className="mk">A</span>Acely</div><span /></div>
        <div className="iv-ready">
          <div className="iv-scorering" style={{ ["--p" as string]: `${scoreDone ? 100 : pct}` }}><b>{scoreDone ? "✓" : `${pct}%`}</b></div>
          <h2>{scoreDone ? "Your report's ready 🎉" : `Scoring your ${isCheckpoint ? "readiness check" : "interview"}… 🧠`}</h2>
          <p className="say">
            {scoreDone
              ? "One quick thing before you see it 👇"
              : scoring.current < scoring.total
                ? `Scored ${scoring.current} of ${scoring.total} answers.`
                : "Preparing your report…"}
          </p>

          {!fbActed ? (
            <div style={{ background: "rgba(255,255,255,0.055)", border: "1px solid rgba(255,255,255,0.12)", borderRadius: 16, padding: "18px 20px", marginTop: 22, width: "100%", maxWidth: 400, textAlign: "left" }}>
              <h4 style={{ margin: "0 0 10px", fontSize: 15, color: "#fff" }}>How was this {isCheckpoint ? "check" : "interview"}?</h4>
              <div style={{ display: "flex", gap: 6, marginBottom: 12 }}>
                {[1, 2, 3, 4, 5].map((n) => (
                  <button key={n} onClick={() => setFbRating(n)} aria-label={`${n} star`}
                    style={{ background: "none", border: "none", cursor: "pointer", fontSize: 28, lineHeight: 1, padding: 0, color: n <= fbRating ? "#f5b301" : "rgba(255,255,255,0.25)" }}>★</button>
                ))}
              </div>
              <textarea value={fbMsg} onChange={(e) => setFbMsg(e.target.value)} rows={2} placeholder="Anything we could do better? (optional)"
                style={{ width: "100%", background: "rgba(255,255,255,0.06)", border: "1px solid rgba(255,255,255,0.14)", borderRadius: 10, padding: "10px 12px", color: "#fff", fontFamily: "inherit", fontSize: 13.5, resize: "none" }} />
              <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginTop: 12 }}>
                <button onClick={() => setFbActed(true)} style={{ background: "none", border: "none", color: "rgba(255,255,255,0.6)", cursor: "pointer", fontSize: 13, textDecoration: "underline" }}>Skip</button>
                <button onClick={sendFeedback} disabled={fbBusy}
                  style={{ background: "var(--grad)", color: "#fff", border: "none", borderRadius: 10, padding: "9px 18px", fontFamily: "inherit", fontWeight: 800, fontSize: 13.5, cursor: fbBusy ? "default" : "pointer", opacity: fbBusy ? 0.6 : 1 }}>
                  {scoreDone ? "See report →" : "Send"}
                </button>
              </div>
            </div>
          ) : (
            <p className="say" style={{ marginTop: 18 }}>{scoreDone ? "Taking you to your report…" : "Thanks! Finishing your scoring…"}</p>
          )}
        </div>
      </div>
    );
  }

  // Calm entry (breathe + nerve check-in)
  if (needNerves) {
    const roundSize = iv.questions.length;
    return (
      <div className="iv iv-scroll">
        <div className="iv-top"><Link href="/dashboard" className="iv-exit">← Exit</Link><div className="iv-brand"><span className="mk">A</span>Acely</div><span /></div>
        {/* Two boxes: left settles the user, right says what this round is and starts it. */}
        <div className="ivr-wrap">
          <div className="ivr">
            <div className="ivr-box ivr-calm">
              <div className="iv-breathe">breathe<br />in… out…</div>
              <h2>{isCheckpoint ? "Your readiness check. Give it your best. 🧭" : isInterview ? "Your mock interview. Take a breath. 🌱" : "Take a breath. This is just practice. 🌱"}</h2>
              <p>
                {isCheckpoint
                  ? "Answer each question once. You’ll get your results at the end."
                  : isInterview
                    ? "Answer each question in one go. Scoring and feedback appear at the end."
                    : "No rush. You can pause or stop at any time."}
              </p>
            </div>

            <div className="ivr-box ivr-round">
              <div className="ivr-kicker">{isCheckpoint ? "Readiness check" : isInterview ? "Mock interview" : "Practice round"}</div>
              <div className="ivr-size">{roundSize} question{roundSize === 1 ? "" : "s"} <span>· about {Math.max(5, Math.round((roundSize * 2.5) / 5) * 5)} min</span></div>
              <ul className="ivr-facts">
                <li>{isInterview ? "Scored once, at the end" : "Feedback after every answer"}</li>
                <li>Pause anytime</li>
                <li>Only you see this</li>
              </ul>

              <div className="ivr-nerve">
                <div className="ivr-nerve-h"><b>How nervous do you feel?</b><span>Optional</span></div>
                <div className="ivr-nerve-row">
                  <span className="ivr-face" aria-hidden="true">{faceFor(nerveVal)}</span>
                  <div className="ivr-slide">
                    <input className="iv-range" type="range" min={1} max={10} value={nerveVal} aria-label="How nervous do you feel, from 1 calm to 10 very nervous"
                      onChange={(e) => { setNerveVal(Number(e.target.value)); setNerveSet(true); }} />
                    <div className="ivr-scale"><span>Calm</span><span>Very nervous</span></div>
                  </div>
                </div>
              </div>

              <button className="iv-start ivr-start" disabled={busy} onClick={async () => {
                // The rating is optional: an untouched slider sends nothing, so no made-up "5" is saved.
                if (nerveSet) {
                  setBusy(true);
                  try { await api.nerves(iv.id, "BEFORE", nerveVal); } catch { /* optional rating: never block the round on it */ }
                  setBusy(false);
                }
                setError("");
                setNeedNerves(false);
              }}>{busy ? "One sec…" : "Start when you're ready →"}</button>
              <button className="iv-skip ivr-skip" onClick={() => { try { localStorage.setItem("ppl_skip_nerves", "1"); } catch { /* ignore */ } setError(""); setNeedNerves(false); }}>Don&apos;t show this screen again</button>
            </div>
          </div>
        </div>
      </div>
    );
  }

  // Interview
  const total = iv.questions.length;
  const isLast = idx === total - 1;
  const allAnswered = iv.questions.every((x) => x.answered);
  // Study / Resume sessions: a knowledge question wants facts, an exam question wants an answer sized to its marks.
  const isKnowledge = q?.questionType === "KNOWLEDGE";
  const marks = q?.marks ?? null;
  const tip = marks != null
    ? MARKS_TIP[marks] ?? `This question is worth ${marks} marks.`
    : isKnowledge
      ? KNOWLEDGE_TIPS[idx % KNOWLEDGE_TIPS.length]
      : TIPS[idx % TIPS.length];
  const fmtMarks = (v: number | null | undefined) => (v == null ? "-" : Number.isInteger(v) ? String(v) : v.toFixed(1));
  // What the answer was judged against — the passage of their notes, or the resume line under test.
  const sourceBox = q?.source ? (
    <details className="iv-source" style={{ marginTop: 14, background: "rgba(255,255,255,0.055)", border: "1px solid rgba(255,255,255,0.12)", borderRadius: 14, padding: "12px 15px", textAlign: "left" }}>
      <summary style={{ cursor: "pointer", fontSize: 13, fontWeight: 700, color: "#fff" }}>
        {q.source.kind === "NOTES" ? "📄" : "📌"}{" "}
        <span className="iv-followtag" style={{ marginLeft: 4, marginRight: 8 }}>{q.source.kind === "NOTES" ? "From your notes" : "From your resume"}</span>
        {q.source.label}
        {q.source.excerpt && <span style={{ fontWeight: 600, color: "rgba(255,255,255,0.55)" }}> · tap to see the {q.source.kind === "NOTES" ? "passage" : "line"}</span>}
      </summary>
      {q.source.excerpt && <p style={{ margin: "9px 0 0", fontSize: 13, lineHeight: 1.6, color: "rgba(255,255,255,0.72)" }}>{q.source.excerpt}</p>}
    </details>
  ) : null;

  // Post-answer coaching (Practice only): score + the 4 axes → strongest signal, main limiter, signal chips.
  // No AI provider could evaluate this answer: there is no real score to coach on.
  const unchecked = answered && !retrying && !isInterview && !!q?.estimated;
  const showCoaching = answered && !retrying && !isInterview && q?.score != null && !!axes && !unchecked;
  // A very low score means the answer missed the question — "your delivery" coaching would be wrong.
  const missed = (q?.score ?? 100) < 25;
  const band = scoreBand(q?.score);
  const moveOn = (q?.score ?? 0) >= 60; // good enough: moving on is the highlighted step, not retrying
  const axisList = axes ? AXES.map((a) => ({ ...a, val: axes[a.key] })) : [];
  const axisMean = axisList.length ? axisList.reduce((s, a) => s + a.val, 0) / axisList.length : 0;
  const strongest = axisList.length ? axisList.reduce((m, a) => (a.val > m.val ? a : m)) : null;
  const weakest = axisList.length ? axisList.reduce((m, a) => (a.val < m.val ? a : m)) : null;

  // Confidence heuristic: a long recording with very few words means the recogniser likely dropped
  // audio — warn the user to review before submitting, so scoring integrity isn't quietly harmed.
  const vWords = (edited || voice.transcript).trim().split(/\s+/).filter(Boolean).length;
  const vDur = voice.durationMs() / 1000;
  const vSparse = isVoice && !voice.listening && vWords > 0 && vDur > 12 && vWords / vDur < 0.6;

  // "Retry scoring": score the answer that is already saved. Nothing is retyped, and no new attempt
  // or session is created.
  async function rescore() {
    if (!q || !iv || sendingRef.current) return;
    sendingRef.current = true;
    setBusy(true);
    setError("");
    setStillBusy(false);
    try {
      const fb = await api.rescore(iv.id, q.id);
      setIv((prev) => prev && ({ ...prev, questions: prev.questions.map((x) => x.id === q.id
        ? { ...x, feedback: fb.feedback, modelAnswer: fb.modelAnswer, score: fb.score, marksAwarded: fb.marksAwarded ?? null, source: fb.source ?? x.source, estimated: !!fb.estimated }
        : x) }));
      if (fb.estimated) setStillBusy(true);
      else {
        setFirstScore(fb.score);
        setAxes({ communication: fb.communication, technicalDepth: fb.technicalDepth, relevance: fb.relevance, clarity: fb.clarity });
      }
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not score your answer");
    } finally {
      sendingRef.current = false;
      setBusy(false);
    }
  }

  async function submit(transcript: string, delivery?: { paceWpm?: number; fillerWords: number; speechClarity?: number }) {
    if (!transcript.trim() || !q || sendingRef.current) return;
    sendingRef.current = true;
    setBusy(true);
    setError("");
    try {
      // A retry re-scores the same question; the first answer scores it fresh.
      const fb = retrying
        ? await api.retry(iv!.id, q.id, transcript, delivery)
        : await api.answer(iv!.id, q.id, transcript, delivery);
      setIv((prev) => {
        if (!prev) return prev;
        let qs = prev.questions.map((x) => x.id === q.id ? { ...x, answered: true, answer: transcript, feedback: fb.feedback, modelAnswer: fb.modelAnswer, score: fb.score, marksAwarded: fb.marksAwarded ?? null, source: fb.source ?? x.source, estimated: !!fb.estimated } : x);
        // a live follow-up slots in right after the question that prompted it
        if (fb.followUp && !qs.some((x) => x.id === fb.followUp!.id)) {
          const pos = qs.findIndex((x) => x.id === q.id);
          qs = [...qs.slice(0, pos + 1), fb.followUp, ...qs.slice(pos + 1)];
        }
        return { ...prev, questions: qs };
      });
      if (retrying) setHasRetried(true);
      else setFirstScore(fb.score);
      setAxes({ communication: fb.communication, technicalDepth: fb.technicalDepth, relevance: fb.relevance, clarity: fb.clarity });
      setShowFull(false);
      setRetrying(false);
      setAnswered(true);
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not score your answer");
    } finally {
      sendingRef.current = false;
      setBusy(false);
    }
  }
  function submitVoice() {
    voice.stop();
    const finalText = (edited || joinAnswer(carry, voice.transcript)).trim();
    const clarity = voice.clarity();
    // Pace & filler words describe how the answer was SPOKEN — if part of it was typed first, measure only
    // the spoken part (and send no delivery metrics if nothing was actually spoken).
    const spoken = carry ? voice.transcript.trim() : finalText;
    submit(finalText, spoken
      ? { ...computeDelivery(spoken, voice.durationMs()), speechClarity: clarity ?? undefined }
      : undefined);
  }
  // Switch how this answer is given without losing a word: what's been said moves into the text box,
  // and typed text stays in place with new speech continuing after it.
  function switchToType() {
    if (voice.listening) voice.stop();
    setText((edited || joinAnswer(carry, voice.transcript)).trim());
    setInputMode("type");
    requestAnimationFrame(() => typeRef.current?.focus());
  }
  function switchToVoice() {
    const typed = text.trim();
    voice.reset();
    setCarry(typed);
    setEdited(typed);
    setInputMode("voice");
    // They asked to speak — start listening straight away instead of waiting for a second tap on the mic.
    voice.start();
  }
  function startRetry() {
    setRetrying(true);
    setError("");
    setText(q?.answer ?? "");
    setEdited(q?.answer ?? "");
    setCarry("");
    voice.reset();
  }
  function next() {
    setStillBusy(false);
    setAnswered(false);
    setRetrying(false);
    setFirstScore(null);
    setHasRetried(false);
    setAxes(null);
    setShowFull(false);
    setText("");
    setEdited("");
    setCarry("");
    voice.reset();
    if (idx < total - 1) setIdx(idx + 1);
  }
  async function finish() {
    if (sendingRef.current) return;
    sendingRef.current = true;
    setBusy(true);
    setError("");
    try {
      // Interview/checkpoint: score one answer per short request (progress shown), then finalize.
      // The feedback card fills the wait — we reveal the report once scoring AND feedback are done.
      if (isInterview) {
        const answeredCount = iv?.questions.filter((x) => x.answered).length ?? 0;
        setScoring({ current: 0, total: answeredCount });
        let res = await api.scoreNext(iv!.id);
        setScoring({ current: res.scored, total: res.total });
        while (!res.done) {
          res = await api.scoreNext(iv!.id);
          setScoring({ current: res.scored, total: res.total });
        }
        await api.complete(iv!.id);
        setScoreDone(true); // navigation happens when feedback is also done (see effect)
        return;
      }
      await api.complete(iv!.id);
      router.push(`/reports/${iv!.id}`);
    } catch (e) {
      setError(e instanceof Error ? e.message : "Could not finish");
      sendingRef.current = false;
      setBusy(false);
      setScoring(null);
    }
  }

  // Post-interview feedback (rated during the scoring wait). Empty = just skip.
  async function sendFeedback() {
    setFbBusy(true);
    try {
      if (fbRating > 0 || fbMsg.trim()) {
        await api.submitFeedback({ rating: fbRating || null, category: "INTERVIEW", message: fbMsg.trim() || null, sessionId: iv!.id });
      }
    } catch { /* non-blocking — never trap the user on feedback */ }
    setFbBusy(false);
    setFbActed(true);
  }

  return (
    <div className={`iv${showCoaching ? " iv-scroll" : ""}`}>
      <div className="iv-top">
        <Link href="/dashboard" className="iv-exit">← Exit</Link>
        <div className="iv-brand"><span className="mk">A</span>Acely</div>
        <div className="iv-meta">
          <span className="iv-dots">{iv.questions.map((_, i) => <i key={i} className={i < idx ? "on" : i === idx ? "cur" : ""} />)}</span>
          <span className="iv-pill">{isVoice ? "🎤 Voice" : "⌨️ Text"} · Q{idx + 1} of {total}</span>
        </div>
      </div>

      <div className="iv-grid">
        <div className={`iv-coach${showCoaching ? " ivc-heardwrap" : ""}`}>
          {showCoaching ? (
            <>
              <div className="ivc-lh"><span className="ic">💬</span><div><b>{isKnowledge ? "How your answer landed" : "What interviewers heard"}</b><span>Your answer impression</span></div></div>
              <div className="ivc-impress">
                <div className="row">
                  <span className={`ivc-chip ${band === "g" ? "good" : "warn"}`}>{missed ? "Missed the question" : BAND_CHIP[band]}</span>
                </div>
                <p>{missed ? "This answer didn't get to what the question asked." : BAND_IMPRESS[band]}</p>
              </div>
              {strongest && weakest && strongest.key !== weakest.key && strongest.val > weakest.val && (
                <div className="ivc-sig">
                  <div className="l"><span>Strongest signal</span><span className="ivc-chip good">{strongest.label}</span></div>
                  <b>Of the four areas we score, this one held up best in this answer.</b>
                </div>
              )}
              {weakest && (
                <div className="ivc-sig">
                  <div className="l"><span>Biggest gap</span><span className="ivc-chip gap">{weakest.label}</span></div>
                  <b>{AXIS_TIP[weakest.key]}</b>
                </div>
              )}
              <div className="ivc-goal">
                <div className="l">◎ Next answer goal</div>
                <p>{isKnowledge
                  ? "Use a simple shape: what it is → how it works → one example."
                  : "Use a simple shape: Situation → your Decision → the Trade-off → the Result."}</p>
              </div>
            </>
          ) : (
            <>
              <div className={`iv-orb${speaking ? " speaking" : ""}`} />
              <div className="iv-who">Your AI coach</div>
              <div className="iv-state">
                {isVoice
                  ? (voice.status === "reconnecting"
                      ? <><span className="d amber" /> Reconnecting voice…</>
                      : voice.status === "blocked"
                        ? <>🔴 Microphone blocked. Allow access in your browser.</>
                        : voice.listening
                          ? <><span className="d" /> Listening…</>
                          : speaking
                            ? <><span className="d" /> Reading the question…</>
                            : <>⚪ Tap the mic when you&apos;re ready</>)
                  : speaking
                    ? <><span className="d" /> Reading the question aloud…</>
                    : "Read the question, then type your answer"}
              </div>
              {(speaking || (isVoice && voice.listening && voice.status !== "reconnecting")) && (
                <div className="iv-wave">{Array.from({ length: 9 }).map((_, i) => <i key={i} />)}</div>
              )}
            </>
          )}
        </div>

        <div className="iv-answer">
          <div className="iv-qlabel">
            Question {idx + 1}
            {q?.followUp && <span className="iv-followtag">↳ Follow-up</span>}
            {marks != null && <span className="iv-followtag">{marks} marks</span>}
            {q?.source?.kind === "RESUME" && <span className="iv-followtag">From your resume · {q.source.label}</span>}
          </div>
          <div className="iv-q">{q?.text}</div>
          {!answered && <button className="iv-replay" onClick={() => q && readAloud(q.text)}>🔊 Repeat question</button>}

          {retrying && (
            <div className="iv-retry-note">↻ Retry your last answer{firstScore != null ? ` (scored ${firstScore})` : ""}. Edit it or start fresh.</div>
          )}

          {(!answered || retrying) ? (
            isVoice ? (
              <>
                <div className="iv-transcript" ref={transcriptRef}>
                  <div className="iv-tlabel iv-tlabel-row">
                    <span>{voice.listening ? "Your answer, live" : edited ? "Review your transcript" : "Your answer"}</span>
                    <button type="button" className="iv-switch" onClick={switchToType} disabled={busy}>⌨️ Type instead</button>
                  </div>
                  {voice.listening ? (
                    <p>{(carry ? joinAnswer(carry, voice.transcript) : voice.transcript) || "Listening…"}<span className="iv-caret" /></p>
                  ) : edited ? (
                    <textarea className="iv-textarea" value={edited} onChange={(e) => setEdited(e.target.value)} rows={4} disabled={busy} />
                  ) : (
                    <p style={{ color: "var(--faint)" }}>Tap the mic and start speaking.</p>
                  )}
                </div>
                {voice.status === "blocked" && (
                  <p className="iv-warn">🎤 Microphone access is blocked. Allow it in your browser&apos;s site settings, or{" "}
                    <button type="button" className="iv-inline-link" onClick={switchToType}>type your answer instead</button>.</p>
                )}
                {vSparse && <p className="iv-warn">⚠️ Review the transcript before submitting. Some words may be missing.</p>}
                <div className="iv-tip">💡 <span>{tip}</span></div>
                <div className="iv-controls">
                  <button className={`iv-mic${voice.listening ? " live" : ""}`} onClick={voice.listening ? voice.stop : voice.start} disabled={busy} style={busy ? { opacity: 0.45, cursor: "not-allowed" } : undefined} aria-label={voice.listening ? "Stop" : "Speak"}>{voice.listening ? "■" : "🎤"}</button>
                  <span className="iv-hint">{busy ? "Checking your answer…" : voice.listening ? "Tap to pause" : edited ? "Tap to add more" : "Tap to speak"}</span>
                  <button className="iv-submit" onClick={submitVoice} disabled={busy || !(edited || voice.transcript).trim()}>{busy ? (isInterview ? "Saving…" : "Scoring…") : "Submit answer →"}</button>
                </div>
              </>
            ) : (
              <>
                <div className="iv-transcript">
                  <div className="iv-tlabel iv-tlabel-row">
                    <span>Your answer</span>
                    {voice.supported && (
                      <button type="button" className="iv-switch" onClick={switchToVoice} disabled={busy}>🎤 Speak instead</button>
                    )}
                  </div>
                  <textarea ref={typeRef} className="iv-textarea" value={text} onChange={(e) => setText(e.target.value)} placeholder="Type your answer… take your time." rows={4} disabled={busy} />
                </div>
                <div className="iv-tip">💡 <span>{tip}</span></div>
                <div className="iv-controls">
                  <button className="iv-submit" style={{ marginLeft: 0 }} onClick={() => submit(text)} disabled={busy || !text.trim()}>{busy ? (isInterview ? "Saving…" : "Scoring…") : "Submit answer →"}</button>
                </div>
              </>
            )
          ) : (
            isInterview ? (
              // Mock Interview / Checkpoint: no inline scoring or retry — just move on.
              <div className="iv-fb">
                <div className="sc">✓ Answer saved</div>
                <p className="ft">{isCheckpoint
                  ? "Your Readiness Check is scored after the last answer."
                  : "Your results will appear after the last answer."}</p>
                <div className="iv-controls">
                  {!isLast
                    ? <button className="iv-submit" onClick={next}>Next question →</button>
                    : <button className="iv-submit" onClick={finish} disabled={busy || !allAnswered}>{busy ? "Scoring…" : "See my results 🎯"}</button>}
                </div>
              </div>
            ) : showCoaching ? (
              <>
                <div className="ivc-scorecard">
                  <div className="ivc-ring" style={{ ["--p" as string]: `${q?.score}`, ["--c" as string]: BAND_RING[band] }}><b>{q?.score}<small>/100</small></b></div>
                  <div className="ivc-scbody">
                    <div className="ivc-verdicts">
                      {marks != null
                        ? <span className="ivc-vpill">{fmtMarks(q?.marksAwarded)} / {marks} marks</span>
                        : !isKnowledge && <span className="ivc-vpill">{verdictLabel(q?.score)}</span>}
                      {weakest && <span className="ivc-vpill warn">{weakest.label} is the main limiter</span>}
                      {hasRetried && firstScore != null && q?.score != null && (
                        <span className={`ivc-vpill ${q.score - firstScore > 0 ? "up" : q.score - firstScore < 0 ? "down" : ""}`}>
                          {firstScore} → {q.score}{q.score - firstScore > 0 ? ` ▲ +${q.score - firstScore}` : q.score - firstScore < 0 ? ` ▼ ${q.score - firstScore}` : " · same"}
                        </span>
                      )}
                    </div>
                    <p className="ivc-reassure">{missed ? "That's what practice is for. Read the example answer below, then retry this one." : BAND_REASSURE[band]}</p>
                  </div>
                </div>

                <div className="ivc-changed">
                  <div className="h"><span className="ic"><svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.6" strokeLinecap="round" strokeLinejoin="round"><path d="M5 19V12M12 19V6M19 19v-4" /></svg></span> What changed your score</div>
                  <p>{q?.feedback}</p>
                  <div className="ivc-signals">
                    {axisList.map((a) => (
                      <span key={a.key} className={`ivc-sg ${a.val >= axisMean ? "up" : "dn"}`}>{a.val >= axisMean ? "▲" : "▼"} {a.label}</span>
                    ))}
                  </div>
                </div>

                {sourceBox}
              </>
            ) : (
              <div className="iv-fb">
                {unchecked ? (
                  <>
                    <div className="sc">⚠️ Answer saved · scoring unavailable</div>
                    <p className="ft">Your answer is saved. Our AI was too busy to score it just now, so it has no score{marks != null ? " or marks" : ""} yet. Tap <b>Retry scoring</b> to score this same answer. You don&apos;t need to type it again, and it doesn&apos;t use another session.</p>
                    {stillBusy && <p className="ft" role="status"><b>Still busy.</b> Your answer is safe. Try again in a minute, or carry on and retry from your report.</p>}
                    <button className="iv-submit" style={{ marginLeft: 0, marginBottom: 12 }} onClick={rescore} disabled={busy}>{busy ? "Scoring…" : "↻ Retry scoring"}</button>
                  </>
                ) : (
                <>
                <div className="sc">
                  Score <b>{q?.score}</b>/100
                  {hasRetried && firstScore != null && q?.score != null && (
                    <span className={`iv-delta ${q.score - firstScore > 0 ? "up" : q.score - firstScore < 0 ? "down" : "flat"}`}>
                      {firstScore} → {q.score}
                      {q.score - firstScore > 0 ? ` ▲ +${q.score - firstScore}` : q.score - firstScore < 0 ? ` ▼ ${q.score - firstScore}` : " · same"}
                    </span>
                  )}
                </div>
                <p className="ft">{q?.feedback}</p>
                {q?.modelAnswer && <details><summary>See a strong example answer</summary><p>{q.modelAnswer}</p></details>}
                {sourceBox}
                </>
                )}
                <div className="iv-controls" style={{ justifyContent: "flex-end" }}>
                  {q?.score != null && (
                    <button className="iv-retry-btn" onClick={startRetry} disabled={busy}>↻ Retry this answer</button>
                  )}
                  {!isLast
                    ? <button className="iv-submit" style={{ marginLeft: 0 }} onClick={next}>Next question →</button>
                    : <button className="iv-submit" style={{ marginLeft: 0 }} onClick={finish} disabled={busy || !allAnswered}>{busy ? "Finishing…" : "See my results 🎯"}</button>}
                </div>
              </div>
            )
          )}
          {error && <p className="iv-err">{error}</p>}
        </div>
      </div>

      {showCoaching && q?.modelAnswer && (
        <div className="ivc-example" ref={exampleRef}>
          <div className="h">💡 A strong example answer</div>
          <p className={`body${showFull ? "" : " fade"}`}>{q.modelAnswer}</p>
          {!showFull && <button className="ivc-more" onClick={() => setShowFull(true)}>Show full answer ▾</button>}
        </div>
      )}

      {/* Pinned to the bottom of the screen, so the next step is always one tap away while reading.
          A low score highlights Retry; a good one highlights moving on. */}
      {showCoaching && (
        <div className="ivc-bar">
          <div className="ivc-bar-in">
            {q?.modelAnswer && !exampleSeen && (
              <button type="button" className="ivc-hint" onClick={() => exampleRef.current?.scrollIntoView({ behavior: "smooth", block: "start" })}>
                💡 A strong example answer is below <span aria-hidden="true">↓</span>
              </button>
            )}
            <div className="ivc-bar-btns">
              <button className={moveOn ? "ivc-next" : "ivc-retry"} onClick={startRetry} disabled={busy}>↻ Retry this answer</button>
              {!isLast
                ? <button className={moveOn ? "ivc-retry" : "ivc-next"} onClick={next}>Next question →</button>
                : <button className={moveOn ? "ivc-retry" : "ivc-next"} onClick={finish} disabled={busy || !allAnswered}>{busy ? "Finishing…" : "See my results 🎯"}</button>}
            </div>
          </div>
        </div>
      )}
    </div>
  );
}

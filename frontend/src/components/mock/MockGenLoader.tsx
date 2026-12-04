"use client";

import { useEffect, useState } from "react";

// Cosmetic, reassuring steps shown while the single generation call runs — reflects what it's doing.
const STEPS = [
  "Analyzing the role",
  "Choosing the right questions",
  "Calibrating to your level",
];

export function MockGenLoader({ title = "Preparing your interview…", steps = STEPS }: { title?: string; steps?: string[] }) {
  const [step, setStep] = useState(0);
  const [slow, setSlow] = useState(false);

  // Free AI providers are sometimes busy. Say so once the usual wait has clearly passed.
  useEffect(() => {
    const id = setTimeout(() => setSlow(true), 20_000);
    return () => clearTimeout(id);
  }, []);

  // Advance forward through the steps once and rest on the last one — never loop back to Step 1.
  useEffect(() => {
    if (step >= steps.length - 1) return;
    const id = setTimeout(() => setStep((s) => s + 1), 1800);
    return () => clearTimeout(id);
  }, [step, steps.length]);

  return (
    <div className="mockgen">
      <div className="mockgen-brand"><span className="mk">A</span>Acely</div>
      <div className="mockgen-orb" />
      <h3>{title}</h3>
      <p className="mockgen-step">{steps[step]} · <b>Step {step + 1} of {steps.length}</b></p>
      <div className="mockgen-dots">
        <i />
        <i />
        <i />
      </div>
      <p className="mockgen-hint">{slow
        ? "The questions are taking longer to generate. Keep this page open for another minute or two."
        : "Usually 5–15 seconds. Take one slow breath. 🌱"}</p>
    </div>
  );
}

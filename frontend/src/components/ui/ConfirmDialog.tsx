"use client";

import { useEffect, useRef } from "react";
import s from "./ConfirmDialog.module.css";

/**
 * The app's confirmation popup — used instead of the browser's own confirm box before anything is
 * deleted. Cancel is focused first (the safe choice), Escape or a click outside cancels.
 */
export function ConfirmDialog({
  open,
  title,
  body,
  confirmLabel = "Delete",
  cancelLabel = "Cancel",
  onConfirm,
  onCancel,
  tone = "danger",
  secondary,
}: {
  open: boolean;
  title: string;
  body?: string;
  confirmLabel?: string;
  cancelLabel?: string;
  onConfirm: () => void;
  onCancel: () => void;
  /** "danger" for deleting; "primary" when confirming is the safe, expected choice. */
  tone?: "danger" | "primary";
  /** A second way forward, shown between Cancel and Confirm. */
  secondary?: { label: string; onClick: () => void };
}) {
  const cancelRef = useRef<HTMLButtonElement>(null);
  const boxRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (!open) return;
    cancelRef.current?.focus();
    function onKey(e: KeyboardEvent) {
      if (e.key === "Escape") onCancel();
      // Tab stays inside the popup: from the last button it wraps to the first, and back.
      if (e.key === "Tab") {
        const buttons = [...(boxRef.current?.querySelectorAll("button") ?? [])];
        if (buttons.length === 0) return;
        const first = buttons[0], last = buttons[buttons.length - 1];
        const inside = boxRef.current?.contains(document.activeElement);
        if (e.shiftKey && (document.activeElement === first || !inside)) { e.preventDefault(); last.focus(); }
        else if (!e.shiftKey && (document.activeElement === last || !inside)) { e.preventDefault(); first.focus(); }
      }
    }
    document.addEventListener("keydown", onKey);
    return () => document.removeEventListener("keydown", onKey);
  }, [open, onCancel]);

  if (!open) return null;
  return (
    <div className={s.backdrop} onMouseDown={(e) => { if (e.target === e.currentTarget) onCancel(); }}>
      <div ref={boxRef} className={s.dialog} role="alertdialog" aria-modal="true" aria-labelledby="confirm-title" aria-describedby={body ? "confirm-body" : undefined}>
        <h2 id="confirm-title" className={s.title}>{title}</h2>
        {body && <p id="confirm-body" className={s.body}>{body}</p>}
        <div className={s.actions}>
          <button ref={cancelRef} className="btn o" onClick={onCancel}>{cancelLabel}</button>
          {secondary && <button className="btn o" onClick={secondary.onClick}>{secondary.label}</button>}
          <button className={tone === "danger" ? `btn ${s.danger}` : "btn"} onClick={onConfirm}>{confirmLabel}</button>
        </div>
      </div>
    </div>
  );
}

"use client";

import { ConfirmDialog } from "./ConfirmDialog";

/**
 * Shown when a round could not start because every AI provider is busy. Nothing was created and no
 * session was used. The user chooses: try again, or carry on with ready-made questions, and is told
 * what those are before choosing.
 */
export function AiBusyDialog({
  open,
  readyMade,
  onRetry,
  onReadyMade,
  onClose,
}: {
  open: boolean;
  /** What the ready-made questions would be, completing "ready-made questions …". */
  readyMade: string;
  onRetry: () => void;
  onReadyMade: () => void;
  onClose: () => void;
}) {
  return (
    <ConfirmDialog
      open={open}
      tone="primary"
      title="Our AI is busy right now"
      body={`We couldn't write new questions for you just now, and nothing was used from your monthly sessions. You can try again, or start with ready-made questions ${readyMade}. If the AI is still busy when you answer, an answer may show as “Not checked yet”, and you can retry it.`}
      cancelLabel="Not now"
      secondary={{ label: "Use ready-made questions", onClick: onReadyMade }}
      confirmLabel="Try again"
      onConfirm={onRetry}
      onCancel={onClose}
    />
  );
}

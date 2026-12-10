"use client";

import { useEffect, useState, useTransition } from "react";
import type { CodeRequestState } from "@/action/authAction";
import { GENERIC_ERROR_MESSAGE } from "@/lib/api/messages";
import { sendCodeRequest } from "@/lib/auth/sendCodeRequest";
import { useResendCountdown } from "@/components/auth/useResendCountdown";

type ResendMessage = { kind: "notice" | "error"; text: string };

/** What to tell the user after a resend; a cooldown refusal says nothing, its countdown does. */
function messageFor(answer: CodeRequestState): ResendMessage | undefined {
  if (answer.email) {
    return { kind: "notice", text: `We sent a new code to ${answer.email}.` };
  }
  if (answer.retryAfterSeconds !== undefined) {
    return undefined;
  }
  if (answer.resendBlocked && answer.error) {
    return { kind: "error", text: answer.error.message };
  }
  return { kind: "error", text: GENERIC_ERROR_MESSAGE };
}

function buttonLabel(pending: boolean, secondsLeft: number): string {
  if (pending) {
    return "Sending…";
  }
  return secondsLeft > 0 ? `Resend code in ${secondsLeft}s` : "Resend code";
}

type Props = {
  email: string;
  resendAt?: number;
  /** A request limit turned resending off. */
  blocked: boolean;
  /** Another request on the code screen is in flight. */
  disabled: boolean;
  onPendingChange: (pending: boolean) => void;
  onAnswer: (answer: CodeRequestState) => void;
};

/** Asks for a new code for the same email once the countdown to `resendAt` has ended. */
export default function ResendCode({ email, resendAt, blocked, disabled, onPendingChange, onAnswer }: Props) {
  const secondsLeft = useResendCountdown(resendAt);
  const [pending, startTransition] = useTransition();
  const [message, setMessage] = useState<ResendMessage>();
  useEffect(() => onPendingChange(pending), [pending, onPendingChange]);

  function resend() {
    startTransition(async () => {
      const answer = await sendCodeRequest(email);
      setMessage(messageFor(answer));
      onAnswer(answer);
    });
  }

  return (
    <div className="resend">
      {message?.kind === "notice" && <p role="status">{message.text}</p>}
      {message?.kind === "error" && (
        <p className="error" role="alert">
          {message.text}
        </p>
      )}
      {!blocked && (
        <button type="button" className="secondary" onClick={resend} disabled={disabled || pending || secondsLeft > 0}>
          {buttonLabel(pending, secondsLeft)}
        </button>
      )}
    </div>
  );
}

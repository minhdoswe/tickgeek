"use client";

import { useState } from "react";
import Link from "next/link";
import CodeForm from "@/components/auth/CodeForm";
import ResendCode from "@/components/auth/ResendCode";
import { useCodeScreenSession } from "@/components/auth/useCodeScreenSession";
import { SIGN_IN } from "@/lib/auth/routeRules";

/**
 * Shows the email the code was sent to, the code form and the resend action. It requests a code
 * only when the user presses resend, never on load (specs/003-validate-code/research.md R10).
 * Rendered only in the browser (ClientCodeScreen), so it can read sessionStorage while creating
 * its state. Verify and resend are disabled while either one's request is in flight.
 */
export default function CodeScreen() {
  const { session, codeGeneration, applyResendAnswer } = useCodeScreenSession();
  const [verifying, setVerifying] = useState(false);
  const [resending, setResending] = useState(false);

  if (!session) {
    return null;
  }
  return (
    <>
      <p className="muted">
        We sent a code to <strong>{session.email}</strong>. <Link href={SIGN_IN}>Use a different email</Link>
      </p>
      <CodeForm key={codeGeneration} email={session.email} disabled={resending} onPendingChange={setVerifying} />
      <ResendCode
        email={session.email}
        resendAt={session.resendAt}
        blocked={session.resendBlocked === true}
        disabled={verifying}
        onPendingChange={setResending}
        onAnswer={applyResendAnswer}
      />
    </>
  );
}

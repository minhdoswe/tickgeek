"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { requestCodeAction, type CodeRequestState } from "@/action/authAction";
import CodeForm from "@/components/auth/CodeForm";
import { GENERIC_ERROR_MESSAGE } from "@/lib/api/messages";
import { readSignInSession, saveSignInSession } from "@/lib/auth/signInSession";

const SIGN_IN = "/sign-in";

function refusalMessage(answer: CodeRequestState): string | undefined {
  return answer.fields?.email?.join(" ") ?? answer.error?.message;
}

/**
 * Sends the code request on first load and shows its answer above the code form
 * (specs/003-validate-code/research.md R10). The form stays visible after a refusal, because an
 * earlier code may still be live. Rendered only in the browser (ClientCodeScreen), so it can
 * read sessionStorage while creating its state.
 */
export default function CodeScreen() {
  const router = useRouter();
  const [email, setEmail] = useState(() => readSignInSession()?.email);
  const [answer, setAnswer] = useState<CodeRequestState>();

  useEffect(() => {
    // Storage, not state, decides: Strict Mode's second run then sees `requested` and sends nothing.
    const session = readSignInSession();
    if (!session) {
      router.replace(SIGN_IN);
      return;
    }
    if (session.requested) {
      return;
    }
    saveSignInSession({ ...session, requested: true });
    requestCodeAction(session.email)
      .then((result) => {
        setAnswer(result);
        if (result.email) {
          setEmail(result.email);
          saveSignInSession({ email: result.email, requested: true });
        }
      })
      .catch(() => setAnswer({ error: { code: "UNKNOWN", message: GENERIC_ERROR_MESSAGE } }));
  }, [router]);

  if (!email) {
    return null;
  }
  const refusal = answer ? refusalMessage(answer) : undefined;
  return (
    <>
      <p className="muted">
        We sent a code to <strong>{email}</strong>. <Link href={SIGN_IN}>Use a different email</Link>
      </p>
      {answer?.notice && (
        <p className="muted" role="status">
          {answer.notice}
        </p>
      )}
      {refusal && (
        <p className="error" role="alert">
          {refusal}
        </p>
      )}
      <CodeForm email={email} />
    </>
  );
}

import { useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import type { CodeRequestState } from "@/action/authAction";
import { sessionAfterResend } from "@/lib/auth/resendSession";
import { readSignInSession, saveSignInSession, type SignInSession } from "@/lib/auth/signInSession";
import { SIGN_IN } from "@/lib/auth/routeRules";

type CodeScreenSession = {
  session?: SignInSession;
  /** Bumped by an accepted resend, so the code form starts again with empty boxes and no error. */
  codeGeneration: number;
  applyResendAnswer: (answer: CodeRequestState) => void;
};

/**
 * The stored sign-in session for the code screen: sends the user to sign in when there is none,
 * and keeps the stored copy in step with each resend answer.
 */
export function useCodeScreenSession(): CodeScreenSession {
  const router = useRouter();
  const [session, setSession] = useState(readSignInSession);
  const [codeGeneration, setCodeGeneration] = useState(0);

  useEffect(() => {
    if (!session) {
      router.replace(SIGN_IN);
    }
  }, [session, router]);

  function applyResendAnswer(answer: CodeRequestState) {
    if (!session) {
      return;
    }
    const next = sessionAfterResend(session, answer);
    saveSignInSession(next);
    setSession(next);
    if (answer.email) {
      setCodeGeneration((generation) => generation + 1);
    }
  }

  return { session, codeGeneration, applyResendAnswer };
}

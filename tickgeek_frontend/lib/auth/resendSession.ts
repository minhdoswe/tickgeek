import type { CodeRequestState } from "@/action/authAction";
import type { SignInSession } from "@/lib/auth/signInSession";

const MILLIS_PER_SECOND = 1000;

/**
 * The session after an accepted code request. It replaces any earlier one, which is what turns a
 * blocked resend back on. The countdown runs on the device clock to the backend's time, so it can
 * be off; an early press gets the cooldown refusal with the real wait.
 */
export function acceptedSession(email: string, resendAvailableAt?: string): SignInSession {
  const resendAt = resendAvailableAt === undefined ? Number.NaN : Date.parse(resendAvailableAt);
  return Number.isNaN(resendAt) ? { email } : { email, resendAt };
}

/** The session after a resend from the code screen, for each kind of answer. */
export function sessionAfterResend(session: SignInSession, answer: CodeRequestState): SignInSession {
  if (answer.email) {
    return acceptedSession(answer.email, answer.resendAvailableAt);
  }
  if (answer.retryAfterSeconds !== undefined) {
    return { ...session, resendAt: Date.now() + answer.retryAfterSeconds * MILLIS_PER_SECOND };
  }
  if (answer.resendBlocked) {
    return { ...session, resendBlocked: true };
  }
  return session;
}

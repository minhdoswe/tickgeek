/**
 * The email handed from the sign-in screen to the code screen, with its resend state, kept in
 * sessionStorage (specs/003-validate-code/research.md R10). Storage can be unavailable (private
 * mode, blocked site data); then every read finds nothing.
 */
export type SignInSession = {
  email: string;
  /** Device-clock time in milliseconds when the resend action becomes available. */
  resendAt?: number;
  /** A request limit turned resending off until the email form gets an accepted request. */
  resendBlocked?: boolean;
};

const KEY = "tickgeek.signIn";

function isSignInSession(value: unknown): value is SignInSession {
  if (typeof value !== "object" || value === null) {
    return false;
  }
  const { email, resendAt, resendBlocked } = value as Record<string, unknown>;
  return (
    typeof email === "string" &&
    (resendAt === undefined || typeof resendAt === "number") &&
    (resendBlocked === undefined || typeof resendBlocked === "boolean")
  );
}

export function readSignInSession(): SignInSession | undefined {
  try {
    const stored = window.sessionStorage.getItem(KEY);
    const parsed: unknown = stored ? JSON.parse(stored) : undefined;
    return isSignInSession(parsed) ? parsed : undefined;
  } catch {
    return undefined;
  }
}

export function saveSignInSession(session: SignInSession): void {
  try {
    window.sessionStorage.setItem(KEY, JSON.stringify(session));
  } catch {
    // Storage unavailable: the code screen then sends the user back to sign in.
  }
}

export function clearSignInSession(): void {
  try {
    window.sessionStorage.removeItem(KEY);
  } catch {
    // Storage unavailable: nothing was stored.
  }
}

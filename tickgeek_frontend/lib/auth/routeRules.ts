/**
 * Who may open which page (specs/004-complete-registration/research.md R14). "Signed in" means
 * the access cookie is present after the proxy's renewal attempt.
 */
export type SessionState = { signedIn: boolean; registering: boolean };

export const HOME = "/";
export const SIGN_IN = "/sign-in";
const CODE_SCREEN = "/sign-in/code";
export const NAME_STEP = "/sign-in/name";

/** Pages /auth/renew may send the browser back to. Each also allows sub-paths and a query string. */
const RENEW_RETURN_PATHS = [HOME];

/**
 * Cleans a `next` value and returns it only if it lands on an allowed page; otherwise HOME.
 * "/abc" allows "/abc", "/abc/25" and "/abc?x=1", not "/abcdef". HOME allows itself and a query only.
 */
export function safeRenewReturn(next: string | null): string {
  if (!next) {
    return HOME;
  }
  let url: URL;
  try {
    url = new URL(next, "http://localhost");
  } catch {
    return HOME;
  }
  if (url.origin !== "http://localhost") {
    return HOME;
  }
  const { pathname, search } = url;
  const allowed = RENEW_RETURN_PATHS.some(
    (base) => pathname === base || (base !== HOME && pathname.startsWith(`${base}/`)),
  );
  return allowed ? pathname + search : HOME;
}

/** The page to send the visitor to instead, or undefined to let the request through. */
export function redirectFor(pathname: string, state: SessionState): string | undefined {
  if (pathname === HOME) {
    return state.signedIn ? undefined : SIGN_IN;
  }
  if (pathname === SIGN_IN || pathname === CODE_SCREEN) {
    return state.signedIn ? HOME : undefined;
  }
  if (pathname === NAME_STEP) {
    if (state.signedIn) {
      return HOME;
    }
    return state.registering ? undefined : SIGN_IN;
  }
  return undefined;
}

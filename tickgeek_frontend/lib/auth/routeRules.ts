/**
 * Who may open which page (specs/004-complete-registration/research.md R14). "Signed in" means
 * the access cookie is present after the proxy's renewal attempt.
 */
export type SessionState = { signedIn: boolean; registering: boolean };

export const HOME = "/";
export const SIGN_IN = "/sign-in";
const CODE_SCREEN = "/sign-in/code";
export const NAME_STEP = "/sign-in/name";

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

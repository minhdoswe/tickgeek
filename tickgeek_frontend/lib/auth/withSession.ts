import { cookies } from "next/headers";
import { redirect } from "next/navigation";
import { ApiError } from "@/lib/api/client";
import { ACCESS_COOKIE, REFRESH_COOKIE, clearSessionCookies, setTokenCookies } from "@/lib/auth/authCookies";
import { SIGN_IN } from "@/lib/auth/routeRules";
import { renewSession } from "@/lib/auth/session";

const UNAUTHORIZED = 401;

/** A new access token after renewing; a refused renewal ends the session and goes to sign in. */
async function renewedAccessToken(): Promise<string> {
  const refreshToken = (await cookies()).get(REFRESH_COOKIE)?.value;
  const renewal = refreshToken ? await renewSession(refreshToken) : ({ kind: "refused" } as const);
  if (renewal.kind === "unavailable") {
    throw renewal.error;
  }
  if (renewal.kind === "refused") {
    await clearSessionCookies();
    redirect(SIGN_IN);
  }
  await setTokenCookies(renewal.tokens);
  return renewal.tokens.accessToken;
}

/**
 * Runs a backend call that needs the access token from a Server Action or a Route Handler. If the
 * token is missing or refused (401), renews the session, saves the new cookies and retries once.
 * Never call it from a page render: cookies can't be set there (research R1).
 *
 * No caller exists yet, by the user's choice (specs/004-complete-registration/plan.md OQ1,
 * Complexity Tracking); the first action that calls the backend with the access token uses it.
 */
export async function withSession<T>(call: (accessToken: string) => Promise<T>): Promise<T> {
  const accessToken = (await cookies()).get(ACCESS_COOKIE)?.value;
  if (accessToken) {
    try {
      return await call(accessToken);
    } catch (error) {
      if (!(error instanceof ApiError && error.status === UNAUTHORIZED)) {
        throw error;
      }
    }
  }
  return call(await renewedAccessToken());
}

import { cookies } from "next/headers";
import type { CodeVerificationResponse } from "@/lib/api/types";

/** Cookie names for the tokens a correct code returns (specs/003-validate-code/research.md R11). */
export const ACCESS_COOKIE = "tg_access";
export const REFRESH_COOKIE = "tg_refresh";
export const REGISTRATION_COOKIE = "tg_registration";

const MILLIS_PER_SECOND = 1000;

/** Seconds from now until the backend's expiry time, so lifetimes stay configured only in the backend. */
function secondsUntil(expiresAt: string): number {
  return Math.max(0, Math.floor((Date.parse(expiresAt) - Date.now()) / MILLIS_PER_SECOND));
}

function cookieOptions(expiresAt: string) {
  return { httpOnly: true, secure: true, sameSite: "lax", path: "/", maxAge: secondsUntil(expiresAt) } as const;
}

/** Sets one outcome's cookies and deletes the other outcome's, so a browser never holds both kinds. */
export async function setOutcomeCookies(response: CodeVerificationResponse): Promise<void> {
  const store = await cookies();
  if (response.outcome === "SIGNED_IN") {
    store.set(ACCESS_COOKIE, response.accessToken, cookieOptions(response.accessTokenExpiresAt));
    store.set(REFRESH_COOKIE, response.refreshToken, cookieOptions(response.refreshTokenExpiresAt));
    store.delete(REGISTRATION_COOKIE);
    return;
  }
  store.set(REGISTRATION_COOKIE, response.registrationToken, cookieOptions(response.registrationExpiresAt));
  store.delete(ACCESS_COOKIE);
  store.delete(REFRESH_COOKIE);
}

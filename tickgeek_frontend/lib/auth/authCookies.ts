import { cookies } from "next/headers";
import type { CodeVerificationResponse, TokenPair } from "@/lib/api/types";

/** Cookie names for the tokens a correct code returns (specs/003-validate-code/research.md R11). */
export const ACCESS_COOKIE = "tg_access";
export const REFRESH_COOKIE = "tg_refresh";
export const REGISTRATION_COOKIE = "tg_registration";

const MILLIS_PER_SECOND = 1000;

/** Seconds from now until the backend's expiry time, so lifetimes stay configured only in the backend. */
function secondsUntil(expiresAt: string): number {
  return Math.max(0, Math.floor((Date.parse(expiresAt) - Date.now()) / MILLIS_PER_SECOND));
}

/** The settings every sign-in cookie uses; Max-Age comes from the backend's expiry time. */
export function cookieOptions(expiresAt: string) {
  return { httpOnly: true, secure: true, sameSite: "lax", path: "/", maxAge: secondsUntil(expiresAt) } as const;
}

/** Sets the access and refresh cookies and deletes the registration cookie. */
export async function setTokenCookies(tokens: TokenPair): Promise<void> {
  const store = await cookies();
  store.set(ACCESS_COOKIE, tokens.accessToken, cookieOptions(tokens.accessTokenExpiresAt));
  store.set(REFRESH_COOKIE, tokens.refreshToken, cookieOptions(tokens.refreshTokenExpiresAt));
  store.delete(REGISTRATION_COOKIE);
}

/** Sets one outcome's cookies and deletes the other outcome's, so a browser never holds both kinds. */
export async function setOutcomeCookies(response: CodeVerificationResponse): Promise<void> {
  if (response.outcome === "SIGNED_IN") {
    await setTokenCookies(response);
    return;
  }
  const store = await cookies();
  store.set(REGISTRATION_COOKIE, response.registrationToken, cookieOptions(response.registrationExpiresAt));
  store.delete(ACCESS_COOKIE);
  store.delete(REFRESH_COOKIE);
}

/** Deletes every sign-in cookie, so the browser holds no token. */
export async function clearSessionCookies(): Promise<void> {
  const store = await cookies();
  store.delete(ACCESS_COOKIE);
  store.delete(REFRESH_COOKIE);
  store.delete(REGISTRATION_COOKIE);
}

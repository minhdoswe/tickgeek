import type { NextRequest, NextResponse } from "next/server";
import { refreshTokens } from "@/lib/api/auth";
import { ApiError } from "@/lib/api/client";
import type { TokenPair } from "@/lib/api/types";
import { ACCESS_COOKIE, REFRESH_COOKIE, REGISTRATION_COOKIE, cookieOptions } from "@/lib/auth/authCookies";

const UNAUTHORIZED = 401;

/** The outcome of one renewal attempt (specs/004-complete-registration/research.md R1, R14). */
export type Renewal =
  | { kind: "renewed"; tokens: TokenPair }
  | { kind: "refused" }
  | { kind: "unavailable"; error: unknown };

/**
 * Trades the refresh token for new tokens. A 401 means the session is over; any other failure
 * (the backend waking up, a network error) leaves the session as it is.
 */
export async function renewSession(refreshToken: string, clientIp?: string): Promise<Renewal> {
  try {
    return { kind: "renewed", tokens: await refreshTokens(refreshToken, clientIp) };
  } catch (error) {
    if (error instanceof ApiError && error.status === UNAUTHORIZED) {
      return { kind: "refused" };
    }
    return { kind: "unavailable", error };
  }
}

/** Puts the new tokens on the incoming request, so the page rendered after the proxy uses them. */
export function forwardSessionCookies(request: NextRequest, tokens: TokenPair): void {
  request.cookies.set(ACCESS_COOKIE, tokens.accessToken);
  request.cookies.set(REFRESH_COOKIE, tokens.refreshToken);
  request.cookies.delete(REGISTRATION_COOKIE);
}

/** Sends the new tokens to the browser, with the same settings as every sign-in cookie. */
export function applySessionCookies(response: NextResponse, tokens: TokenPair): void {
  response.cookies.set(ACCESS_COOKIE, tokens.accessToken, cookieOptions(tokens.accessTokenExpiresAt));
  response.cookies.set(REFRESH_COOKIE, tokens.refreshToken, cookieOptions(tokens.refreshTokenExpiresAt));
  response.cookies.delete(REGISTRATION_COOKIE);
}

/** Tells the browser to forget a session the backend refused. */
export function dropSessionCookies(response: NextResponse): void {
  response.cookies.delete(ACCESS_COOKIE);
  response.cookies.delete(REFRESH_COOKIE);
}

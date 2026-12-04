import { cookies } from "next/headers";
import { redirect } from "next/navigation";
import type { NextRequest } from "next/server";
import { ACCESS_COOKIE, clearSessionCookies } from "@/lib/auth/authCookies";
import { SIGN_IN, safeRenewReturn } from "@/lib/auth/routeRules";

/** Marks a renewal in progress; a second hit while it is set means renewal didn't help. */
const RENEWING_COOKIE = "tg_renewing";
const RENEWING_SECONDS = 10;

/**
 * Reached when the backend refused the access token during a page render, where cookies can't be
 * set. Drops the access cookie and goes back, so the proxy renews; a second hit within 10 s signs
 * the browser out instead (specs/004-complete-registration/research.md R13).
 */
export async function GET(request: NextRequest) {
  const store = await cookies();
  if (store.has(RENEWING_COOKIE)) {
    await clearSessionCookies();
    store.delete(RENEWING_COOKIE);
    redirect(SIGN_IN);
  }
  store.delete(ACCESS_COOKIE);
  store.set(RENEWING_COOKIE, "1", {
    httpOnly: true,
    secure: true,
    sameSite: "lax",
    path: "/",
    maxAge: RENEWING_SECONDS,
  });
  redirect(safeRenewReturn(request.nextUrl.searchParams.get("next")));
}

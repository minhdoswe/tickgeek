import { NextResponse, type NextRequest } from "next/server";
import { clientIpFrom } from "@/lib/auth/clientIp";
import { ACCESS_COOKIE, REFRESH_COOKIE, REGISTRATION_COOKIE } from "@/lib/auth/authCookies";
import { redirectFor } from "@/lib/auth/routeRules";
import {
  applySessionCookies,
  dropSessionCookies,
  forwardSessionCookies,
  renewSession,
  type Renewal,
} from "@/lib/auth/session";

/** Renew if 
 *  - access token is not exist
 *  - refresh token is not exist
 */
async function renewIfNeeded(request: NextRequest): Promise<Renewal | undefined> {
  const refreshToken = request.cookies.get(REFRESH_COOKIE)?.value;
  if (request.cookies.has(ACCESS_COOKIE) || !refreshToken) {
    return undefined;
  }
  return renewSession(refreshToken, clientIpFrom(request.headers));
}

/**

 * (specs/004-complete-registration/research.md R1, R14).
 */
export async function proxy(request: NextRequest) {
  const renewal = await renewIfNeeded(request);
  if (renewal?.kind === "renewed") {

    forwardSessionCookies(request, renewal.tokens);
  }
  const target = redirectFor(request.nextUrl.pathname, {
    signedIn: request.cookies.has(ACCESS_COOKIE),
    registering: request.cookies.has(REGISTRATION_COOKIE),
  });
  const response = target
    ? NextResponse.redirect(new URL(target, request.url))
    : NextResponse.next({ request: { headers: request.headers } });
  if (renewal?.kind === "renewed") {
    applySessionCookies(response, renewal.tokens);
  } else if (renewal?.kind === "refused") {
    dropSessionCookies(response);
  }
  return response;
}

export const config = {
  // /auth/* are route handlers that manage the cookies themselves.
  matcher: ["/((?!_next/static|_next/image|favicon.ico|auth/).*)"],
};

import { NextResponse, type NextRequest } from "next/server";
import { signOut } from "@/lib/api/auth";
import { ACCESS_COOKIE, REFRESH_COOKIE, REGISTRATION_COOKIE } from "@/lib/auth/authCookies";
import { SIGN_IN } from "@/lib/auth/routeRules";

/** 303 turns the form's POST into a GET of the sign-in page. */
const SEE_OTHER = 303;

/**
 * Signs this device out (specs/004-complete-registration/research.md R12). The sign-out form posts
 * here as a plain HTML form, so the browser loads /sign-in as a full page and no hidden page keeps
 * the signed-in user's state. The browser drops its tokens even when the backend can't be reached,
 * so a failed revoke is ignored on purpose (spec FR-013).
 */
export async function POST(request: NextRequest) {
  const refreshToken = request.cookies.get(REFRESH_COOKIE)?.value;
  if (refreshToken) {
    try {
      await signOut(refreshToken);
    } catch {
      // The refresh token then stays valid on the server until it expires (spec edge cases).
    }
  }
  // A relative Location: request.url holds the server's bind address (0.0.0.0 in Docker), not the
  // host the browser used.
  const response = new NextResponse(null, { status: SEE_OTHER, headers: { Location: SIGN_IN } });
  response.cookies.delete(ACCESS_COOKIE);
  response.cookies.delete(REFRESH_COOKIE);
  response.cookies.delete(REGISTRATION_COOKIE);
  return response;
}

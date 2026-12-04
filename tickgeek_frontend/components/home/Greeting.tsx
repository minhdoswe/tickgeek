import { cookies } from "next/headers";
import { redirect } from "next/navigation";
import { ApiError } from "@/lib/api/client";
import type { MeResponse } from "@/lib/api/types";
import { getMe } from "@/lib/api/users";
import { ACCESS_COOKIE } from "@/lib/auth/authCookies";
import { SIGN_IN } from "@/lib/auth/routeRules";

const UNAUTHORIZED = 401;
/** A page render can't renew the token itself (specs/004-complete-registration/research.md R13). */
const RENEW = "/auth/renew?next=/";

/** The signed-in account, or undefined when the backend refuses the token. */
async function loadMe(accessToken: string): Promise<MeResponse | undefined> {
  try {
    return await getMe(accessToken);
  } catch (error) {
    if (error instanceof ApiError && error.status === UNAUTHORIZED) {
      return undefined;
    }
    throw error;
  }
}

export default async function Greeting() {
  const accessToken = (await cookies()).get(ACCESS_COOKIE)?.value;
  if (!accessToken) {
    redirect(SIGN_IN);
  }
  const me = await loadMe(accessToken);
  if (!me) {
    redirect(RENEW);
  }
  return <h1>Hi {me.firstName}</h1>;
}

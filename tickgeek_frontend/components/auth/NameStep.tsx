import { cookies } from "next/headers";
import { redirect } from "next/navigation";
import NameForm from "@/components/auth/NameForm";
import { lookupRegistration } from "@/lib/api/auth";
import { ApiError } from "@/lib/api/client";
import type { RegistrationLookupResponse } from "@/lib/api/types";
import { REGISTRATION_COOKIE } from "@/lib/auth/authCookies";
import { SIGN_IN } from "@/lib/auth/routeRules";

/** The registration, or undefined when the backend says the token can't be used any more. */
async function usableRegistration(token: string): Promise<RegistrationLookupResponse | undefined> {
  try {
    return await lookupRegistration(token);
  } catch (error) {
    if (error instanceof ApiError && error.code === "REGISTRATION_EXPIRED") {
      return undefined;
    }
    throw error;
  }
}

/** Opens only with a usable registration token (specs/004-complete-registration/research.md R7). */
export default async function NameStep() {
  const token = (await cookies()).get(REGISTRATION_COOKIE)?.value;
  if (!token) {
    redirect(SIGN_IN);
  }
  const registration = await usableRegistration(token);
  if (!registration) {
    redirect(SIGN_IN);
  }
  return (
    <>
      <h1>Create your account for {registration.email}</h1>
      <NameForm />
    </>
  );
}

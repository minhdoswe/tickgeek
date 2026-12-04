"use server";

import { cookies } from "next/headers";
import { redirect } from "next/navigation";
import { register } from "@/lib/api/auth";
import { REGISTRATION_COOKIE, setOutcomeCookies } from "@/lib/auth/authCookies";
import { HOME } from "@/lib/auth/routeRules";
import { formText, toFormState, type FormState } from "@/action/formState";

/** The backend's REGISTRATION_EXPIRED message, for a browser whose registration cookie is gone. */
const EXPIRED_STATE: FormState = {
  error: { code: "REGISTRATION_EXPIRED", message: "Your sign-up has expired. Sign in again." },
};

/**
 * Creates the account from the name step. On success the sign-in cookies replace the registration
 * cookie and the user goes to the main page (specs/004-complete-registration/research.md R14).
 */
export async function createAccountAction(_state: FormState, formData: FormData): Promise<FormState> {
  const registrationToken = (await cookies()).get(REGISTRATION_COOKIE)?.value;
  if (!registrationToken) {
    return EXPIRED_STATE;
  }
  try {
    const signedIn = await register(registrationToken, formText(formData, "firstName"), formText(formData, "lastName"));
    await setOutcomeCookies(signedIn);
  } catch (error) {
    return toFormState(error);
  }
  redirect(HOME);
}

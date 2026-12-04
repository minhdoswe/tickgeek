"use server";

import { requestCode, verifyCode } from "@/lib/api/auth";
import { setOutcomeCookies } from "@/lib/auth/authCookies";
import { formText, toFormState, type FormState } from "@/action/formState";
import { HOME, NAME_STEP } from "@/lib/auth/routeRules";


export type CodeRequestState = FormState & { email?: string };

/** Sends the code request from the email form; `email` is the backend's normalized email. */
export async function requestCodeAction(email: string): Promise<CodeRequestState> {
  try {
    const sent = await requestCode(email);
    return {
      notice: `We sent a 6-digit code to ${sent.email}. It is valid for ${sent.codeValidMinutes} minutes.`,
      email: sent.email,
    };
  } catch (error) {
    return toFormState(error);
  }
}

/**
 * Checks the code and keeps the returned tokens in httpOnly cookies; no token reaches the page.
 * Returns where to go next (specs/004-complete-registration/research.md R14).
 */
export async function verifyCodeAction(_state: FormState, formData: FormData): Promise<FormState> {
  try {
    const result = await verifyCode(formText(formData, "email"), formText(formData, "code"));
    await setOutcomeCookies(result);
    return { next: result.outcome === "SIGNED_IN" ? HOME : NAME_STEP };
  } catch (error) {
    return toFormState(error);
  }
}

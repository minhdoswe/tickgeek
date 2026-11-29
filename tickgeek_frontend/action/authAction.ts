"use server";

import { requestCode, verifyCode } from "@/lib/api/auth";
import { setOutcomeCookies } from "@/lib/auth/authCookies";
import { formText, toFormState, type FormState } from "@/action/formState";

const SIGNED_IN_NOTICE = "You're signed in.";
const EMAIL_VERIFIED_NOTICE = "Email verified.";

export type CodeRequestState = FormState & { email?: string };

/** Sends the code request from the code screen; `email` is the backend's normalized email. */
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

/** Checks the code and keeps the returned tokens in httpOnly cookies; no token reaches the page. */
export async function verifyCodeAction(_state: FormState, formData: FormData): Promise<FormState> {
  try {
    const result = await verifyCode(formText(formData, "email"), formText(formData, "code"));
    await setOutcomeCookies(result);
    return { notice: result.outcome === "SIGNED_IN" ? SIGNED_IN_NOTICE : EMAIL_VERIFIED_NOTICE };
  } catch (error) {
    return toFormState(error);
  }
}

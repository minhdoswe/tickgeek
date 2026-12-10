import { ApiError } from "@/lib/api/client";
import type { ApiErrorCode, FieldErrors } from "@/lib/api/types";
import { GENERIC_ERROR_MESSAGE } from "@/lib/api/messages";

/** What a Server Action hands back to its form through useActionState. */
export type FormState = {
  error?: { code: ApiErrorCode | "UNKNOWN"; message: string };
  fields?: FieldErrors;
  notice?: string;
  /** Where to go after success; the form navigates there. */
  next?: string;
  /** The backend's Retry-After, sent only with a cooldown refusal. */
  retryAfterSeconds?: number;
};


export function toFormState(error: unknown): FormState {
  if (error instanceof ApiError) {
    return {
      error: { code: error.code, message: error.message },
      fields: error.fields,
      retryAfterSeconds: error.retryAfterSeconds,
    };
  }
  return { error: { code: "UNKNOWN", message: GENERIC_ERROR_MESSAGE } };
}

export function formText(formData: FormData, name: string): string {
  const value = formData.get(name);
  return typeof value === "string" ? value : "";
}

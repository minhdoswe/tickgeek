"use client";

import { useState, type SubmitEvent } from "react";
import { useRouter } from "next/navigation";
import { saveSignInSession } from "@/lib/auth/signInSession";

const EMAIL_MAX_LENGTH = 254;
const MISSING_MESSAGE = "Enter your email address.";
const INVALID_MESSAGE = "Enter a valid email address.";
const CODE_SCREEN = "/sign-in/code";

/**
 * Browser-side check before moving on. The backend check stays the source of truth
 * (specs/001-request-code/research.md R11).
 */
function emailProblem(input: HTMLInputElement): string | undefined {
  if (input.validity.valueMissing) {
    return MISSING_MESSAGE;
  }
  if (input.validity.typeMismatch) {
    return INVALID_MESSAGE;
  }
  return undefined;
}

/** Goes to the code screen at once; the code screen sends the code request (specs/003-validate-code/research.md R10). */
export default function EmailForm() {
  const router = useRouter();
  const [localError, setLocalError] = useState<string>();

  function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    const input = event.currentTarget.elements.namedItem("email");
    if (!(input instanceof HTMLInputElement)) {
      return;
    }
    const problem = emailProblem(input);
    setLocalError(problem);
    if (!problem) {
      saveSignInSession({ email: input.value.trim() });
      router.push(CODE_SCREEN);
    }
  }

  return (
    <form onSubmit={handleSubmit} noValidate>
      <label>
        Email address
        <input
          type="email"
          name="email"
          autoComplete="email"
          required
          maxLength={EMAIL_MAX_LENGTH}
          aria-invalid={localError ? true : undefined}
          aria-describedby="email-error"
          onChange={() => setLocalError(undefined)}
        />
      </label>
      {localError && (
        <p className="error" id="email-error" role="alert">
          {localError}
        </p>
      )}
      <button type="submit">Continue</button>
    </form>
  );
}

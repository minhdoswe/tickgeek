"use client";

import { startTransition, useActionState, useState, type SubmitEvent } from "react";
import { useRouter } from "next/navigation";
import { requestCodeAction, type CodeRequestState } from "@/action/authAction";
import { GENERIC_ERROR_MESSAGE } from "@/lib/api/messages";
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

function refusalMessage(answer: CodeRequestState): string | undefined {
  return answer.fields?.email?.join(" ") ?? answer.error?.message;
}

/**
 * Sends the code request and waits for it. Only an accepted request leads to the code screen;
 * a refusal stays here (specs/003-validate-code/research.md R10).
 */
export default function EmailForm() {
  const router = useRouter();
  const [localError, setLocalError] = useState<string>();
  const [answer, requestCode, pending] = useActionState(
    async (_previous: CodeRequestState, email: string): Promise<CodeRequestState> => {
      let result: CodeRequestState;
      try {
        result = await requestCodeAction(email);
      } catch {
        return { error: { code: "UNKNOWN", message: GENERIC_ERROR_MESSAGE } };
      }
      if (result.email) {
        saveSignInSession({ email: result.email });
        router.push(CODE_SCREEN);
      }
      return result;
    },
    {},
  );

  function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    // Dispatched by hand, not through <form action>, so React does not clear the email box.
    event.preventDefault();
    const input = event.currentTarget.elements.namedItem("email");
    if (pending || !(input instanceof HTMLInputElement)) {
      return;
    }
    const problem = emailProblem(input);
    setLocalError(problem);
    if (!problem) {
      const email = input.value.trim();
      startTransition(() => requestCode(email));
    }
  }

  const message = localError ?? (pending ? undefined : refusalMessage(answer));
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
          aria-invalid={message ? true : undefined}
          aria-describedby="email-error"
          onChange={() => setLocalError(undefined)}
        />
      </label>
      {message && (
        <p className="error" id="email-error" role="alert">
          {message}
        </p>
      )}
      <button type="submit" disabled={pending}>
        {pending ? "Sending…" : "Continue"}
      </button>
    </form>
  );
}

"use client";

import { useActionState, useEffect, useState, type SubmitEvent } from "react";
import { verifyCodeAction } from "@/action/authAction";
import type { FormState } from "@/action/formState";
import CodeInput, { CODE_LENGTH } from "@/components/auth/CodeInput";
import FieldError from "@/components/auth/FieldError";
import { clearSignInSession } from "@/lib/auth/signInSession";

/** `refusals` counts refused checks; a new count remounts the boxes empty (US5). */
type CodeFormState = FormState & { refusals: number };

const INITIAL_STATE: CodeFormState = { refusals: 0 };
const INCOMPLETE_MESSAGE = "Enter the full 6-digit code.";
const SLOW_AFTER_MS = 5000;

async function verify(previous: CodeFormState, formData: FormData): Promise<CodeFormState> {
  const next = await verifyCodeAction(previous, formData);
  return { ...next, refusals: previous.refusals + (next.error ? 1 : 0) };
}

type Props = { email: string };

export default function CodeForm({ email }: Props) {
  const [state, formAction, pending] = useActionState(verify, INITIAL_STATE);
  const [localError, setLocalError] = useState<string>();
  const [slow, setSlow] = useState(false);

  useEffect(() => {
    if (!pending) {
      return;
    }
    const timer = setTimeout(() => setSlow(true), SLOW_AFTER_MS);
    return () => {
      clearTimeout(timer);
      setSlow(false);
    };
  }, [pending]);

  useEffect(() => {
    if (state.notice) {
      clearSignInSession();
    }
  }, [state.notice]);

  function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    const code = new FormData(event.currentTarget).get("code");
    const complete = typeof code === "string" && code.length === CODE_LENGTH;
    if (!complete) {
      event.preventDefault();
    }
    setLocalError(complete ? undefined : INCOMPLETE_MESSAGE);
  }

  return (
    <form action={formAction} onSubmit={handleSubmit} noValidate>
      <input type="hidden" name="email" value={email} />
      <CodeInput key={state.refusals} onChange={() => setLocalError(undefined)} />
      {localError ? (
        <p className="error" role="alert">
          {localError}
        </p>
      ) : (
        <FieldError fields={state.fields} name="code" />
      )}
      {!localError && state.error && !state.fields && (
        <p className="error" role="alert">
          {state.error.message}
        </p>
      )}
      {state.notice && (
        <p className="muted" role="status">
          {state.notice}
        </p>
      )}
      {pending && slow && (
        <p className="muted" role="status">
          Waking up the server, please wait. This can take up to a minute.
        </p>
      )}
      <button type="submit" disabled={pending}>
        {pending ? "Verifying…" : "Verify"}
      </button>
    </form>
  );
}

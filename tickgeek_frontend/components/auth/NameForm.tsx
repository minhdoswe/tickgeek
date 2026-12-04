"use client";

import { startTransition, useActionState, useState, type SubmitEvent } from "react";
import Link from "next/link";
import { createAccountAction } from "@/action/registrationAction";
import type { FormState } from "@/action/formState";
import FieldError from "@/components/auth/FieldError";
import type { FieldErrors } from "@/lib/api/types";
import { nameProblem, type NameBox } from "@/lib/auth/nameRules";

const BOXES: { name: string; box: NameBox; label: string; autoComplete: string }[] = [
  { name: "firstName", box: "first", label: "First name", autoComplete: "given-name" },
  { name: "lastName", box: "last", label: "Last name", autoComplete: "family-name" },
];
const SIGN_IN = "/sign-in";

/** The empty and length checks the browser can make; the backend checks everything (FR-008). */
function localProblems(formData: FormData): FieldErrors | undefined {
  const problems: FieldErrors = {};
  for (const { name, box } of BOXES) {
    const value = formData.get(name);
    const problem = nameProblem(typeof value === "string" ? value : "", box);
    if (problem) {
      problems[name] = [problem];
    }
  }
  return Object.keys(problems).length ? problems : undefined;
}

/**
 * First and last name. Dispatched by hand, not through <form action>, so React keeps the typed
 * names after a refusal (as EmailForm does).
 */
export default function NameForm() {
  const [state, createAccount, pending] = useActionState(createAccountAction, {} satisfies FormState);
  const [local, setLocal] = useState<FieldErrors>();

  function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    if (pending) {
      return;
    }
    const formData = new FormData(event.currentTarget);
    const problems = localProblems(formData);
    setLocal(problems);
    if (!problems) {
      startTransition(() => createAccount(formData));
    }
  }

  function clearLocal(name: string) {
    setLocal((current) => (current?.[name] ? { ...current, [name]: [] } : current));
  }

  const fields = local ?? (pending ? undefined : state.fields);
  const expired = !pending && state.error?.code === "REGISTRATION_EXPIRED";
  return (
    <form onSubmit={handleSubmit} noValidate>
      {BOXES.map(({ name, label, autoComplete }) => (
        <label key={name}>
          {label}
          <input
            name={name}
            autoComplete={autoComplete}
            required
            aria-invalid={fields?.[name]?.length ? true : undefined}
            aria-describedby={`${name}-error`}
            onChange={() => clearLocal(name)}
          />
          <FieldError fields={fields} name={name} />
        </label>
      ))}
      {!pending && state.error && !state.fields && (
        <p className="error" role="alert">
          {state.error.message} {expired && <Link href={SIGN_IN}>Sign in again</Link>}
        </p>
      )}
      <button type="submit" disabled={pending}>
        {pending ? "Creating…" : "Create account"}
      </button>
    </form>
  );
}

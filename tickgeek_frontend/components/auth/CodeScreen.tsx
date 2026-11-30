"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import CodeForm from "@/components/auth/CodeForm";
import { readSignInSession } from "@/lib/auth/signInSession";

const SIGN_IN = "/sign-in";

/**
 * Shows the email the code was sent to and the code form. It sends no code request; the email
 * form already did (specs/003-validate-code/research.md R10). Rendered only in the browser
 * (ClientCodeScreen), so it can read sessionStorage while creating its state.
 */
export default function CodeScreen() {
  const router = useRouter();
  const [email] = useState(() => readSignInSession()?.email);

  useEffect(() => {
    if (!email) {
      router.replace(SIGN_IN);
    }
  }, [email, router]);

  if (!email) {
    return null;
  }
  return (
    <>
      <p className="muted">
        We sent a code to <strong>{email}</strong>. <Link href={SIGN_IN}>Use a different email</Link>
      </p>
      <CodeForm email={email} />
    </>
  );
}

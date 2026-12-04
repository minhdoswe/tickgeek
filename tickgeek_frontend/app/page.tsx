import { Suspense } from "react";
import Greeting from "@/components/home/Greeting";
import SignOutForm from "@/components/home/SignOutForm";

/** The main page. The proxy lets only signed-in users in (specs/004-complete-registration/research.md R14). */
export default function Home() {
  return (
    <main>
      <p className="wordmark">TickGeek</p>
      <Suspense fallback={<p className="muted">Loading…</p>}>
        <Greeting />
      </Suspense>
      <SignOutForm />
    </main>
  );
}

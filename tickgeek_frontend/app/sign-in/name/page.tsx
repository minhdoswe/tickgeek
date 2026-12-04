import { Suspense } from "react";
import FreshOnVisit from "@/components/auth/FreshOnVisit";
import NameStep from "@/components/auth/NameStep";

export default function SignInNamePage() {
  return (
    <FreshOnVisit>
      <Suspense fallback={<p className="muted">Loading…</p>}>
        <NameStep />
      </Suspense>
    </FreshOnVisit>
  );
}

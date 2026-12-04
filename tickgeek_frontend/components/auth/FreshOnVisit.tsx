"use client";

import { Fragment, type ReactNode } from "react";
import { useRouter } from "next/navigation";

/**
 * Starts its content fresh on every new visit. With cacheComponents, Next.js keeps a page it
 * navigates away from mounted but hidden, with its state, and runs its effects again when it comes
 * back. The sign-in screens must not reuse that state: an old "go to /" from the code form, or the
 * email of an earlier attempt. bfcacheId changes on push and replace navigations and stays the same
 * on back/forward, so back/forward still restores what the user typed (Next.js docs:
 * guides/preserving-ui-state, functions/use-router#bfcacheid).
 */
export default function FreshOnVisit({ children }: { children: ReactNode }) {
  const { bfcacheId } = useRouter();
  return <Fragment key={bfcacheId}>{children}</Fragment>;
}

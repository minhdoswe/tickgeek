import { apiFetch } from "@/lib/api/client";
import type { MeResponse } from "@/lib/api/types";

/** The signed-in account (specs/004-complete-registration/contracts/auth-api.md). */
export function getMe(accessToken: string): Promise<MeResponse> {
  return apiFetch("/users/me", { accessToken });
}

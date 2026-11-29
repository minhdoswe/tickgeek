import { apiFetch } from "@/lib/api/client";
import type { CodeRequestResponse, CodeVerificationResponse } from "@/lib/api/types";

const AUTH = "/auth";

export function requestCode(email: string): Promise<CodeRequestResponse> {
  return apiFetch(`${AUTH}/code-requests`, { method: "POST", body: { email } });
}

export function verifyCode(email: string, code: string): Promise<CodeVerificationResponse> {
  return apiFetch(`${AUTH}/code-verifications`, { method: "POST", body: { email, code } });
}

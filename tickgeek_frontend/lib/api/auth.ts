import { apiFetch } from "@/lib/api/client";
import type {
  CodeRequestResponse,
  CodeVerificationResponse,
  RegistrationLookupResponse,
  SignedInResponse,
  TokenPair,
} from "@/lib/api/types";

const AUTH = "/auth";

export function requestCode(email: string): Promise<CodeRequestResponse> {
  return apiFetch(`${AUTH}/code-requests`, { method: "POST", body: { email } });
}

export function verifyCode(email: string, code: string): Promise<CodeVerificationResponse> {
  return apiFetch(`${AUTH}/code-verifications`, { method: "POST", body: { email, code } });
}

/** The email of a usable registration token (specs/004-complete-registration/contracts/auth-api.md). */
export function lookupRegistration(registrationToken: string): Promise<RegistrationLookupResponse> {
  return apiFetch(`${AUTH}/registration-lookups`, { method: "POST", body: { registrationToken } });
}

export function register(registrationToken: string, firstName: string, lastName: string): Promise<SignedInResponse> {
  return apiFetch(`${AUTH}/registrations`, { method: "POST", body: { registrationToken, firstName, lastName } });
}

/** Renews the session; the refresh token in the answer replaces the one sent. */
export function refreshTokens(refreshToken: string, clientIp?: string): Promise<TokenPair> {
  return apiFetch(`${AUTH}/token-refreshes`, { method: "POST", body: { refreshToken }, clientIp });
}

export function signOut(refreshToken: string): Promise<void> {
  return apiFetch(`${AUTH}/sign-outs`, { method: "POST", body: { refreshToken } });
}

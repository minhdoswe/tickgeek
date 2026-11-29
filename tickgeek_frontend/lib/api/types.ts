/**
 * Types for the backend auth API (specs/001-request-code/contracts/auth-api.md,
 * specs/003-validate-code/contracts/auth-api.md).
 */

export type CodeRequestResponse = {
  email: string;
  codeValidMinutes: number;
  resendAvailableAt: string;
};

export type SignedInResponse = {
  outcome: "SIGNED_IN";
  accessToken: string;
  accessTokenExpiresAt: string;
  refreshToken: string;
  refreshTokenExpiresAt: string;
};

export type RegistrationRequiredResponse = {
  outcome: "REGISTRATION_REQUIRED";
  email: string;
  registrationToken: string;
  registrationExpiresAt: string;
};

export type CodeVerificationResponse = SignedInResponse | RegistrationRequiredResponse;

export type ApiErrorCode = "VALIDATION_FAILED" | "TOO_MANY_REQUESTS" | "INVALID_CODE" | "CODE_ATTEMPTS_EXCEEDED";

export type FieldErrors = Record<string, string[]>;

export type ApiErrorBody = {
  error: ApiErrorCode;
  message: string;
  fields?: FieldErrors;
};

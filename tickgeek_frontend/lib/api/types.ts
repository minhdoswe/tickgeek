/**
 * Types for the backend auth API (specs/001-request-code/contracts/auth-api.md,
 * specs/003-validate-code/contracts/auth-api.md, specs/004-complete-registration/contracts/auth-api.md).
 */

export type CodeRequestResponse = {
  email: string;
  codeValidMinutes: number;
  resendAvailableAt: string;
};

/** What a refresh returns: the tokens alone, with no outcome. */
export type TokenPair = {
  accessToken: string;
  accessTokenExpiresAt: string;
  refreshToken: string;
  refreshTokenExpiresAt: string;
};

export type SignedInResponse = TokenPair & { outcome: "SIGNED_IN" };

export type RegistrationRequiredResponse = {
  outcome: "REGISTRATION_REQUIRED";
  email: string;
  registrationToken: string;
  registrationExpiresAt: string;
};

export type CodeVerificationResponse = SignedInResponse | RegistrationRequiredResponse;

export type RegistrationLookupResponse = {
  email: string;
  registrationExpiresAt: string;
};

export type MeResponse = {
  id: string;
  email: string;
  firstName: string;
  lastName: string;
};

export type ApiErrorCode =
  | "VALIDATION_FAILED"
  | "TOO_MANY_REQUESTS"
  | "INVALID_CODE"
  | "CODE_ATTEMPTS_EXCEEDED"
  | "REGISTRATION_EXPIRED"
  | "REFRESH_REJECTED"
  | "ACCOUNT_NOT_FOUND";

export type FieldErrors = Record<string, string[]>;

export type ApiErrorBody = {
  error: ApiErrorCode;
  message: string;
  fields?: FieldErrors;
};

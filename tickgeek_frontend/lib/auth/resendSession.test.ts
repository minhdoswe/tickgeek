import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { CodeRequestState } from "@/action/authAction";
import { acceptedSession, sessionAfterResend } from "@/lib/auth/resendSession";
import type { SignInSession } from "@/lib/auth/signInSession";

const NOW = Date.parse("2026-12-10T10:00:00Z");
const EMAIL = "ana@example.com";
const TOO_MANY = { code: "TOO_MANY_REQUESTS" as const, message: "Too many requests. Please try again later." };

describe("resendSession", () => {
  beforeEach(() => {
    vi.useFakeTimers();
    vi.setSystemTime(NOW);
  });
  afterEach(() => {
    vi.useRealTimers();
  });

  it("counts down to the backend's time after an accepted request", () => {
    expect(acceptedSession(EMAIL, "2026-12-10T10:01:00Z")).toEqual({ email: EMAIL, resendAt: NOW + 60_000 });
  });

  it("leaves resend available when the backend's time can't be read", () => {
    expect(acceptedSession(EMAIL, "not a date")).toEqual({ email: EMAIL });
    expect(acceptedSession(EMAIL)).toEqual({ email: EMAIL });
  });

  it("replaces a blocked session after an accepted resend", () => {
    const blocked: SignInSession = { email: EMAIL, resendBlocked: true };
    const answer: CodeRequestState = { email: EMAIL, resendAvailableAt: "2026-12-10T10:01:00Z" };

    expect(sessionAfterResend(blocked, answer)).toEqual({ email: EMAIL, resendAt: NOW + 60_000 });
  });

  it("restarts the countdown from the server's wait after a cooldown refusal", () => {
    const answer: CodeRequestState = { error: TOO_MANY, retryAfterSeconds: 45 };

    expect(sessionAfterResend({ email: EMAIL }, answer)).toEqual({ email: EMAIL, resendAt: NOW + 45_000 });
  });

  it("turns resend off after any other limit", () => {
    const answer: CodeRequestState = { error: TOO_MANY, resendBlocked: true };

    expect(sessionAfterResend({ email: EMAIL, resendAt: NOW }, answer)).toEqual({
      email: EMAIL,
      resendAt: NOW,
      resendBlocked: true,
    });
  });

  it("keeps the session as it is after any other failure", () => {
    const session: SignInSession = { email: EMAIL, resendAt: NOW };
    const answer: CodeRequestState = { error: { code: "UNKNOWN", message: "Something went wrong." } };

    expect(sessionAfterResend(session, answer)).toBe(session);
  });
});

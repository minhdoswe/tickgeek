import { beforeEach, describe, expect, it, vi } from "vitest";
import { requestCodeAction, verifyCodeAction } from "@/action/authAction";
import { requestCode, verifyCode } from "@/lib/api/auth";
import { ApiError } from "@/lib/api/client";
import { GENERIC_ERROR_MESSAGE } from "@/lib/api/messages";

vi.mock("@/lib/api/auth", () => ({ requestCode: vi.fn(), verifyCode: vi.fn() }));
vi.mock("@/lib/auth/authCookies", () => ({ setOutcomeCookies: vi.fn() }));
vi.mock("@/lib/auth/clientIp", () => ({ clientIp: vi.fn() }));

const EMAIL = "ana@example.com";
const TOO_MANY_STATUS = 429;
const SERVER_ERROR_STATUS = 500;

describe("requestCodeAction", () => {
  beforeEach(() => {
    vi.mocked(requestCode).mockReset();
  });

  it("passes the backend's resend time through on an accepted request", async () => {
    vi.mocked(requestCode).mockResolvedValue({
      email: EMAIL,
      codeValidMinutes: 10,
      resendAvailableAt: "2026-12-10T10:01:00Z",
    });

    const answer = await requestCodeAction(" Ana@Example.com ");

    expect(answer.email).toBe(EMAIL);
    expect(answer.resendAvailableAt).toBe("2026-12-10T10:01:00Z");
    expect(answer.resendBlocked).toBeUndefined();
  });

  it("returns the wait on a cooldown refusal and leaves resend on", async () => {
    const wait = "Please wait 45 seconds before requesting another code.";
    vi.mocked(requestCode).mockRejectedValue(
      new ApiError(TOO_MANY_STATUS, "TOO_MANY_REQUESTS", wait, undefined, 45),
    );

    const answer = await requestCodeAction(EMAIL);

    expect(answer.retryAfterSeconds).toBe(45);
    expect(answer.error?.message).toBe(wait);
    expect(answer.resendBlocked).toBeUndefined();
  });

  it("turns resend off on any other limit", async () => {
    const generic = "Too many requests. Please try again later.";
    vi.mocked(requestCode).mockRejectedValue(new ApiError(TOO_MANY_STATUS, "TOO_MANY_REQUESTS", generic));

    const answer = await requestCodeAction(EMAIL);

    expect(answer.resendBlocked).toBe(true);
    expect(answer.error?.message).toBe(generic);
  });

  it("returns the error without turning resend off on a server error", async () => {
    vi.mocked(requestCode).mockRejectedValue(new ApiError(SERVER_ERROR_STATUS, "UNKNOWN", GENERIC_ERROR_MESSAGE));

    const answer = await requestCodeAction(EMAIL);

    expect(answer.error).toEqual({ code: "UNKNOWN", message: GENERIC_ERROR_MESSAGE });
    expect(answer.resendBlocked).toBeUndefined();
  });

  it("turns a failure that is not an API error into the generic error", async () => {
    vi.mocked(requestCode).mockRejectedValue(new TypeError("fetch failed"));

    const answer = await requestCodeAction(EMAIL);

    expect(answer.error).toEqual({ code: "UNKNOWN", message: GENERIC_ERROR_MESSAGE });
  });
});

describe("verifyCodeAction", () => {
  function codeForm(email: string, code: string): FormData {
    const form = new FormData();
    form.set("email", email);
    form.set("code", code);
    return form;
  }

  beforeEach(() => {
    vi.mocked(verifyCode).mockReset();
  });

  it("checks the submitted email and code and goes home when signed in", async () => {
    vi.mocked(verifyCode).mockResolvedValue({
      outcome: "SIGNED_IN",
      accessToken: "access",
      accessTokenExpiresAt: "2026-12-10T10:10:00Z",
      refreshToken: "refresh",
      refreshTokenExpiresAt: "2026-12-17T10:00:00Z",
    });

    const state = await verifyCodeAction({}, codeForm(EMAIL, "123456"));

    expect(verifyCode).toHaveBeenCalledWith(EMAIL, "123456");
    expect(state).toEqual({ next: "/" });
  });

  it("goes to the name step for an email without an account", async () => {
    vi.mocked(verifyCode).mockResolvedValue({
      outcome: "REGISTRATION_REQUIRED",
      email: EMAIL,
      registrationToken: "token",
      registrationExpiresAt: "2026-12-10T10:30:00Z",
    });

    const state = await verifyCodeAction({}, new FormData());

    expect(verifyCode).toHaveBeenCalledWith("", "");
    expect(state).toEqual({ next: "/sign-in/name" });
  });
});

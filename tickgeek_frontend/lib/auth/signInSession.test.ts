import { beforeEach, describe, expect, it } from "vitest";
import { clearSignInSession, readSignInSession, saveSignInSession } from "@/lib/auth/signInSession";

const KEY = "tickgeek.signIn";
const EMAIL = "ana@example.com";

describe("signInSession", () => {
  beforeEach(() => {
    window.sessionStorage.clear();
  });

  it("reads back what it saved, resend state included", () => {
    saveSignInSession({ email: EMAIL, resendAt: 1_000, resendBlocked: true });

    expect(readSignInSession()).toEqual({ email: EMAIL, resendAt: 1_000, resendBlocked: true });
  });

  it("still reads a session stored before resend existed", () => {
    window.sessionStorage.setItem(KEY, JSON.stringify({ email: EMAIL }));

    expect(readSignInSession()).toEqual({ email: EMAIL });
  });

  it.each([
    ["no email", { resendAt: 1_000 }],
    ["a resend time that is not a number", { email: EMAIL, resendAt: "soon" }],
    ["a block flag that is not a boolean", { email: EMAIL, resendBlocked: "yes" }],
    ["not an object", "ana@example.com"],
  ])("refuses a stored session with %s", (_case, stored) => {
    window.sessionStorage.setItem(KEY, JSON.stringify(stored));

    expect(readSignInSession()).toBeUndefined();
  });

  it("finds nothing when the stored value is not JSON", () => {
    window.sessionStorage.setItem(KEY, "{");

    expect(readSignInSession()).toBeUndefined();
  });

  it("finds nothing after clearing", () => {
    saveSignInSession({ email: EMAIL });
    clearSignInSession();

    expect(readSignInSession()).toBeUndefined();
  });
});

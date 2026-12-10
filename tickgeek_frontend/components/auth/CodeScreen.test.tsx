import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { verifyCodeAction, type CodeRequestState } from "@/action/authAction";
import type { FormState } from "@/action/formState";
import CodeScreen from "@/components/auth/CodeScreen";
import { GENERIC_ERROR_MESSAGE } from "@/lib/api/messages";
import { sendCodeRequest } from "@/lib/auth/sendCodeRequest";
import { readSignInSession, saveSignInSession, type SignInSession } from "@/lib/auth/signInSession";

const router = vi.hoisted(() => ({ replace: vi.fn(), push: vi.fn() }));
vi.mock("next/navigation", () => ({ useRouter: () => router }));
vi.mock("@/lib/auth/sendCodeRequest", () => ({ sendCodeRequest: vi.fn() }));
vi.mock("@/action/authAction", () => ({ verifyCodeAction: vi.fn(), requestCodeAction: vi.fn() }));

const NOW = Date.parse("2026-12-10T10:00:00Z");
const SECOND = 1000;
const EMAIL = "ana@example.com";
const LIMIT_MESSAGE = "Too many requests. Please try again later.";
const TOO_MANY = { code: "TOO_MANY_REQUESTS" as const, message: LIMIT_MESSAGE };

function showScreen(session: SignInSession = { email: EMAIL, resendAt: NOW - SECOND }) {
  saveSignInSession(session);
  return render(<CodeScreen />);
}

function resendButton(): HTMLButtonElement {
  return screen.getByRole("button", { name: /resend code|sending/i });
}

async function pressResend(answer: CodeRequestState) {
  vi.mocked(sendCodeRequest).mockResolvedValue(answer);
  await act(async () => fireEvent.click(resendButton()));
}

function fillCode() {
  "123456".split("").forEach((digit, index) => {
    fireEvent.change(screen.getByLabelText(`Digit ${index + 1} of 6`), { target: { value: digit } });
  });
}

function pending<T>() {
  let resolve: (value: T) => void = () => undefined;
  const promise = new Promise<T>((done) => {
    resolve = done;
  });
  return { promise, resolve };
}

describe("CodeScreen resend", () => {
  beforeEach(() => {
    vi.useFakeTimers({ toFake: ["Date", "setInterval", "clearInterval"] });
    vi.setSystemTime(NOW);
    window.sessionStorage.clear();
    vi.mocked(sendCodeRequest).mockReset();
    vi.mocked(verifyCodeAction).mockReset();
  });
  afterEach(() => {
    cleanup();
    vi.useRealTimers();
  });

  it("sends the user to sign in when there is no stored email", () => {
    render(<CodeScreen />);

    expect(router.replace).toHaveBeenCalledWith("/sign-in");
  });

  it("requests nothing on load or reload", () => {
    showScreen().unmount();
    showScreen();

    expect(sendCodeRequest).not.toHaveBeenCalled();
  });

  it("counts down, then offers the resend", () => {
    showScreen({ email: EMAIL, resendAt: NOW + 60 * SECOND });
    expect(resendButton()).toHaveProperty("disabled", true);
    expect(resendButton().textContent).toBe("Resend code in 60s");

    act(() => vi.advanceTimersByTime(60 * SECOND));

    expect(resendButton().textContent).toBe("Resend code");
    expect(resendButton()).toHaveProperty("disabled", false);
  });

  it("starts over after an accepted resend: empty boxes, a notice and a new countdown", async () => {
    showScreen();
    fireEvent.change(screen.getByLabelText("Digit 1 of 6"), { target: { value: "7" } });

    await pressResend({ email: EMAIL, resendAvailableAt: "2026-12-10T10:01:00Z" });

    expect(screen.getByRole("status").textContent).toBe(`We sent a new code to ${EMAIL}.`);
    expect(screen.getByLabelText("Digit 1 of 6")).toHaveProperty("value", "");
    expect(resendButton().textContent).toBe("Resend code in 60s");
    expect(readSignInSession()).toEqual({ email: EMAIL, resendAt: NOW + 60 * SECOND });
  });

  it("clears the too-many-tries message after an accepted resend", async () => {
    const attempts = "Too many incorrect tries. Request a new code.";
    vi.mocked(verifyCodeAction).mockResolvedValue({ error: { code: "CODE_ATTEMPTS_EXCEEDED", message: attempts } });
    showScreen();
    fillCode();
    await act(async () => fireEvent.click(screen.getByRole("button", { name: "Verify" })));
    expect(screen.getByText(attempts)).toBeTruthy();

    await pressResend({ email: EMAIL, resendAvailableAt: "2026-12-10T10:01:00Z" });

    expect(screen.queryByText(attempts)).toBeNull();
  });

  it("counts down from the server's wait when the countdown ended too early", async () => {
    showScreen({ email: EMAIL, resendAt: NOW - 120 * SECOND });

    await pressResend({ error: TOO_MANY, retryAfterSeconds: 20 });

    expect(resendButton().textContent).toBe("Resend code in 20s");
    expect(screen.queryByRole("alert")).toBeNull();
  });

  it("turns resend off after another limit, and keeps it off after a reload", async () => {
    showScreen();
    await pressResend({ error: TOO_MANY, resendBlocked: true });

    expect(screen.getByRole("alert").textContent).toBe(LIMIT_MESSAGE);
    expect(screen.queryByRole("button", { name: /resend/i })).toBeNull();
    expect(screen.getByRole("button", { name: "Verify" })).toHaveProperty("disabled", false);

    cleanup();
    render(<CodeScreen />);
    expect(screen.queryByRole("button", { name: /resend/i })).toBeNull();
  });

  it("keeps the button after a failure and shows the generic message", async () => {
    showScreen();

    await pressResend({ error: { code: "UNKNOWN", message: GENERIC_ERROR_MESSAGE } });

    expect(screen.getByRole("alert").textContent).toBe(GENERIC_ERROR_MESSAGE);
    expect(resendButton().textContent).toBe("Resend code");
    expect(resendButton()).toHaveProperty("disabled", false);
  });

  it("keeps the countdown going across a reload", () => {
    showScreen({ email: EMAIL, resendAt: NOW + 40 * SECOND });
    act(() => vi.advanceTimersByTime(10 * SECOND));
    cleanup();

    render(<CodeScreen />);

    expect(resendButton().textContent).toBe("Resend code in 30s");
  });

  it("disables resend while a code check is in flight", async () => {
    const check = pending<FormState>();
    vi.mocked(verifyCodeAction).mockReturnValue(check.promise);
    showScreen();
    fillCode();

    await act(async () => fireEvent.click(screen.getByRole("button", { name: "Verify" })));
    expect(resendButton()).toHaveProperty("disabled", true);

    await act(async () => check.resolve({ error: { code: "INVALID_CODE", message: "That code is incorrect." } }));
    expect(resendButton()).toHaveProperty("disabled", false);
  });

  it("disables Verify while a resend is in flight", async () => {
    const resend = pending<CodeRequestState>();
    vi.mocked(sendCodeRequest).mockReturnValue(resend.promise);
    showScreen();

    await act(async () => fireEvent.click(resendButton()));
    expect(screen.getByRole("button", { name: "Verify" })).toHaveProperty("disabled", true);
    expect(resendButton().textContent).toBe("Sending…");

    await act(async () => resend.resolve({ error: { code: "UNKNOWN", message: GENERIC_ERROR_MESSAGE } }));
    expect(screen.getByRole("button", { name: "Verify" })).toHaveProperty("disabled", false);
  });
});

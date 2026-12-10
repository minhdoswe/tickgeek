import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import EmailForm from "@/components/auth/EmailForm";
import { sendCodeRequest } from "@/lib/auth/sendCodeRequest";
import { readSignInSession, saveSignInSession } from "@/lib/auth/signInSession";

const router = vi.hoisted(() => ({ replace: vi.fn(), push: vi.fn() }));
vi.mock("next/navigation", () => ({ useRouter: () => router }));
vi.mock("@/lib/auth/sendCodeRequest", () => ({ sendCodeRequest: vi.fn() }));

const NOW = Date.parse("2026-12-10T10:00:00Z");
const EMAIL = "ana@example.com";

async function continueWith(email: string) {
  fireEvent.change(screen.getByLabelText("Email address"), { target: { value: email } });
  await act(async () => fireEvent.click(screen.getByRole("button", { name: "Continue" })));
}

describe("EmailForm", () => {
  beforeEach(() => {
    vi.useFakeTimers({ toFake: ["Date"] });
    vi.setSystemTime(NOW);
    window.sessionStorage.clear();
    vi.mocked(sendCodeRequest).mockReset();
    router.push.mockReset();
  });
  afterEach(() => {
    cleanup();
    vi.useRealTimers();
  });

  it("stores the resend time and opens the code screen after an accepted request", async () => {
    saveSignInSession({ email: "old@example.com", resendBlocked: true });
    vi.mocked(sendCodeRequest).mockResolvedValue({ email: EMAIL, resendAvailableAt: "2026-12-10T10:01:00Z" });
    render(<EmailForm />);

    await continueWith(" Ana@Example.com ");

    expect(sendCodeRequest).toHaveBeenCalledWith("Ana@Example.com");
    expect(readSignInSession()).toEqual({ email: EMAIL, resendAt: NOW + 60_000 });
    expect(router.push).toHaveBeenCalledWith("/sign-in/code");
  });

  it("stays and shows the refusal when the request is refused", async () => {
    const generic = "Too many requests. Please try again later.";
    vi.mocked(sendCodeRequest).mockResolvedValue({
      error: { code: "TOO_MANY_REQUESTS", message: generic },
      resendBlocked: true,
    });
    render(<EmailForm />);

    await continueWith(EMAIL);

    expect(screen.getByRole("alert").textContent).toBe(generic);
    expect(router.push).not.toHaveBeenCalled();
    expect(readSignInSession()).toBeUndefined();
  });
});

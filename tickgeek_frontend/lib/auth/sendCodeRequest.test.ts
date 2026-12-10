import { describe, expect, it, vi } from "vitest";
import { requestCodeAction } from "@/action/authAction";
import { GENERIC_ERROR_MESSAGE } from "@/lib/api/messages";
import { sendCodeRequest } from "@/lib/auth/sendCodeRequest";

vi.mock("@/action/authAction", () => ({ requestCodeAction: vi.fn() }));

describe("sendCodeRequest", () => {
  it("returns the action's answer", async () => {
    const answer = { email: "ana@example.com", resendAvailableAt: "2026-12-10T10:01:00Z" };
    vi.mocked(requestCodeAction).mockResolvedValue(answer);

    await expect(sendCodeRequest("ana@example.com")).resolves.toEqual(answer);
  });

  it("turns a call that fails outright into the generic error", async () => {
    vi.mocked(requestCodeAction).mockRejectedValue(new TypeError("Failed to fetch"));

    await expect(sendCodeRequest("ana@example.com")).resolves.toEqual({
      error: { code: "UNKNOWN", message: GENERIC_ERROR_MESSAGE },
    });
  });
});

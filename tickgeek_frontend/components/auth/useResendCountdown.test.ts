import { act, renderHook } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { useResendCountdown } from "@/components/auth/useResendCountdown";

const NOW = Date.parse("2026-12-10T10:00:00Z");
const SECOND = 1000;

describe("useResendCountdown", () => {
  beforeEach(() => {
    vi.useFakeTimers();
    vi.setSystemTime(NOW);
  });
  afterEach(() => {
    vi.useRealTimers();
  });

  it("counts down once a second and stops at 0", () => {
    const { result } = renderHook(() => useResendCountdown(NOW + 3 * SECOND));
    expect(result.current).toBe(3);

    act(() => vi.advanceTimersByTime(SECOND));
    expect(result.current).toBe(2);

    act(() => vi.advanceTimersByTime(5 * SECOND));
    expect(result.current).toBe(0);
  });

  it("is ready at once when the device clock is past the resend time", () => {
    const { result } = renderHook(() => useResendCountdown(NOW - 30 * SECOND));

    expect(result.current).toBe(0);
  });

  it("is ready when there is no resend time", () => {
    const { result } = renderHook(() => useResendCountdown(undefined));

    expect(result.current).toBe(0);
  });

  it("starts a new countdown from the current time when the target changes", () => {
    const { result, rerender } = renderHook(({ resendAt }) => useResendCountdown(resendAt), {
      initialProps: { resendAt: NOW + SECOND },
    });
    act(() => vi.advanceTimersByTime(10 * SECOND));
    expect(result.current).toBe(0);

    rerender({ resendAt: NOW + 10 * SECOND + 45 * SECOND });
    expect(result.current).toBe(45);
  });

  it("catches up after the tab was throttled", () => {
    const { result } = renderHook(() => useResendCountdown(NOW + 60 * SECOND));

    vi.setSystemTime(NOW + 50 * SECOND);
    act(() => vi.advanceTimersByTime(SECOND));

    expect(result.current).toBe(9);
  });
});

import { useEffect, useState } from "react";

const TICK_MILLIS = 1000;

function secondsLeft(resendAt: number | undefined, now: number): number {
  return resendAt === undefined ? 0 : Math.max(0, Math.ceil((resendAt - now) / TICK_MILLIS));
}

/**
 * Seconds until `resendAt` on the device clock, never below 0. The clock keeps ticking while there
 * is a target, so a new target never starts from a stale time, and each tick reads the clock again,
 * so a throttled background tab catches up instead of drifting.
 */
export function useResendCountdown(resendAt: number | undefined): number {
  const [now, setNow] = useState(() => Date.now());
  const hasTarget = resendAt !== undefined;

  useEffect(() => {
    if (!hasTarget) {
      return;
    }
    const timer = setInterval(() => setNow(Date.now()), TICK_MILLIS);
    return () => clearInterval(timer);
  }, [hasTarget]);

  return secondsLeft(resendAt, now);
}

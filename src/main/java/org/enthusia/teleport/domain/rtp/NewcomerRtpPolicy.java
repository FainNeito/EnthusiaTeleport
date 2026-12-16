package org.enthusia.teleport.domain.rtp;

/** Optional finite allowance; owns no platform state or usage counter. */
public final class NewcomerRtpPolicy {
    public static final long MAX_WINDOW_SECONDS = 86_400L;
    private static final long TICKS_PER_SECOND = 20L;

    private NewcomerRtpPolicy() {
    }

    /** Round up for display only, after checking the exact tick boundary. */
    public static long remainingSeconds(long windowSeconds, int playedTicks) {
        if (windowSeconds <= 0 || playedTicks < 0) {
            return 0;
        }
        long remaining = Math.min(windowSeconds, MAX_WINDOW_SECONDS) * TICKS_PER_SECOND - playedTicks;
        return remaining <= 0 ? 0 : Math.ceilDiv(remaining, TICKS_PER_SECOND);
    }

    public static int limit(int existingLimit, int newcomerTotal, long remainingSeconds) {
        if (existingLimit < 0 || newcomerTotal <= 0 || remainingSeconds <= 0) {
            return existingLimit;
        }
        return Math.max(existingLimit, newcomerTotal);
    }
}

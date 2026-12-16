package org.enthusia.teleport.domain.rtp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;

final class NewcomerRtpPolicyTest {
    private static final long WINDOW = 86_400L;
    private static final int DAY_TICKS = 1_728_000;

    @Test
    void raisesOrdinaryLimitWithoutReducingRankOrUnlimitedAccess() {
        assertEquals(3, NewcomerRtpPolicy.limit(1, 3, WINDOW));
        assertEquals(10, NewcomerRtpPolicy.limit(10, 3, WINDOW));
        assertEquals(-1, NewcomerRtpPolicy.limit(-1, 3, WINDOW));
    }

    @Test
    void tickAccurateBoundaryAndDisplayOnlyRounding() {
        assertEquals(WINDOW, NewcomerRtpPolicy.remainingSeconds(WINDOW, 0));
        assertEquals(WINDOW, NewcomerRtpPolicy.remainingSeconds(WINDOW, 1));
        assertEquals(WINDOW - 1, NewcomerRtpPolicy.remainingSeconds(WINDOW, 20));
        assertEquals(1, NewcomerRtpPolicy.remainingSeconds(WINDOW, DAY_TICKS - 1));
        assertEquals(0, NewcomerRtpPolicy.remainingSeconds(WINDOW, DAY_TICKS));
        assertEquals(0, NewcomerRtpPolicy.remainingSeconds(WINDOW, DAY_TICKS + 1));
        assertEquals(0, NewcomerRtpPolicy.remainingSeconds(Long.MAX_VALUE, DAY_TICKS));
        assertEquals(0, NewcomerRtpPolicy.remainingSeconds(Long.MAX_VALUE, Integer.MAX_VALUE));
    }

    @Test
    void disabledInvalidOrUnknownEligibilityDoesNotGrantBonus() {
        assertEquals(0, NewcomerRtpPolicy.remainingSeconds(WINDOW, -1));
        assertEquals(0, NewcomerRtpPolicy.remainingSeconds(0, 0));
        assertEquals(0, NewcomerRtpPolicy.remainingSeconds(Long.MIN_VALUE, 0));
        assertEquals(1, NewcomerRtpPolicy.limit(1, 0, WINDOW));
        assertEquals(1, NewcomerRtpPolicy.limit(1, -1, WINDOW));
        assertEquals(1, NewcomerRtpPolicy.limit(1, 3, 0));
    }
}

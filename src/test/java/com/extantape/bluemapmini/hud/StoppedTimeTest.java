package com.extantape.bluemapmini.hud;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Which worlds show no clock (K1032). The Waycave stops time in its cave with the advance_time game rule, and the
 * clock used to show one time there that never moved. The game rule itself needs a running server, so the bot suite
 * checks it on a real world; this checks the rule.
 */
class StoppedTimeTest {
    @Test
    void timeRunsInAnOrdinaryWorld() {
        assertFalse(HudManager.timeStandsStill(false, true), "Control: the overworld shows the clock");
        assertFalse(HudManager.timeStandsStill(false, null), "An unknown rule leaves the clock on");
    }

    @Test
    void timeStandsStillWithAdvanceTimeOff() {
        assertTrue(HudManager.timeStandsStill(false, false), "As in the Waycave's cave");
    }

    @Test
    void timeStandsStillInTheNetherAndEnd() {
        assertTrue(HudManager.timeStandsStill(true, true));
        assertTrue(HudManager.timeStandsStill(true, null));
    }
}

package com.extantape.bluemapmini.hud;

import org.bukkit.entity.Player;

/**
 * Posse's two answers that decide player dots, as {@link PosseLink} finds them. Each call throws if Posse can't give an
 * answer, so a failure is never taken for a yes.
 */
interface PosseCircles {
    /** Stands for an installed Posse too old to have both checks (before 0.12.0). It says no to everything. */
    PosseCircles TOO_OLD = new PosseCircles() {
        @Override
        public boolean circlesSetUp() {
            return false;
        }

        @Override
        public boolean inSharedCircle(Player viewer, Player other) {
            return false;
        }

        @Override
        public String toString() {
            return "a Posse older than 0.12.0";
        }
    };

    /** Whether Posse is running with at least one circle (Posse 0.12.0 and newer). */
    boolean circlesSetUp();

    /** Whether the viewer shares a circle with the other player, or either has posse.bypass (Posse 0.11.3 and newer). */
    boolean inSharedCircle(Player viewer, Player other);
}

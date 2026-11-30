package com.extantape.posse.api;

import org.bukkit.entity.Player;

/**
 * A test stand-in with the real interface's name, the circles-only check BlueMapMini looks for, and chat's check,
 * which BlueMapMini must not use for dots. BlueMapMini reaches the real interface by reflection.
 */
public interface ReachService {
    boolean mayReach(Player from, Player to);

    boolean inSharedCircle(Player viewer, Player to);
}

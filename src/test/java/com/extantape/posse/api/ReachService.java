package com.extantape.posse.api;

import org.bukkit.entity.Player;

/**
 * A test stand-in with the real interface's name: the circles-only check BlueMapMini uses for dots, and chat's checks,
 * which it uses for shares and must not use for dots. BlueMapMini reaches the real interface by reflection.
 */
public interface ReachService {
    boolean mayReach(Player from, Player to);

    boolean maySpeak(Player player);

    boolean inSharedCircle(Player viewer, Player to);
}

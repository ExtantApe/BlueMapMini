package com.extantape.posse.api;

import org.bukkit.entity.Player;

/**
 * A test stand-in with the name and the one method BlueMapMini looks for. BlueMapMini reaches the real interface by
 * reflection and has no dependency on Posse.
 */
public interface ReachService {
    boolean mayReach(Player from, Player to);
}

package com.extantape.bluemapmini.hud;

import com.extantape.bluemapmini.config.HudConfig;
import com.extantape.bluemapmini.share.ShareService;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.ServicesManager;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.function.BiPredicate;

/**
 * Posse's ReachService, reached by reflection through the services manager. BlueMapMini has no compile or load-order
 * dependency on Posse: a load-order entry once made a loop between the two (see LoadOrderTest).
 */
final class PosseLink {
    private static final String SERVICE = "com.extantape.posse.api.ReachService";

    private PosseLink() {}

    /**
     * Posse's reach check as it is right now, or null if Posse is missing, disabled, older than 0.11.0 or not offering
     * the service itself. The check it returns throws if a call fails, and never turns a failure into a yes.
     */
    static BiPredicate<Player, Player> find(PluginManager plugins, ServicesManager services) {
        Plugin posse = plugins.getPlugin("Posse");
        if (posse == null || !posse.isEnabled()) return null;
        if (ShareService.posseGuard(HudConfig.ShareAudience.POSSE, posse.getPluginMeta().getVersion()) != null) return null;
        try {
            // The interface as Posse's own class loader knows it, which is the key Posse registered it under.
            Class<?> type = Class.forName(SERVICE, false, posse.getClass().getClassLoader());
            RegisteredServiceProvider<?> registration = services.getRegistration(type);
            if (registration == null || registration.getPlugin() != posse) return null;
            return check(registration.getProvider(), type.getMethod("mayReach", Player.class, Player.class));
        } catch (ClassNotFoundException | NoSuchMethodException e) {
            return null;
        }
    }

    private static BiPredicate<Player, Player> check(Object service, Method mayReach) {
        return (viewer, other) -> {
            try {
                return Boolean.TRUE.equals(mayReach.invoke(service, viewer, other));
            } catch (IllegalAccessException | InvocationTargetException e) {
                throw new IllegalStateException("Posse's reach check failed", e);
            }
        };
    }
}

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
     * Posse's circles-only check as it is right now ({@code inSharedCircle}, added in Posse 0.11.3). Chat's reach check
     * isn't used for dots, because it also lets in anyone in the same world.
     * <p>
     * Null if Posse is missing, disabled or not offering the service itself. {@link PlayerDots#NO_CIRCLES_CHECK} if
     * the installed Posse is too old to have the check. The check returned throws if a call fails, and never turns a
     * failure into a yes.
     */
    static BiPredicate<Player, Player> find(PluginManager plugins, ServicesManager services) {
        return find(plugins, services, SERVICE);
    }

    /** The same under another interface name, so a test can stand in for a Posse without the check. */
    static BiPredicate<Player, Player> find(PluginManager plugins, ServicesManager services, String serviceName) {
        Plugin posse = plugins.getPlugin("Posse");
        if (posse == null || !posse.isEnabled()) return null;
        if (ShareService.posseGuard(HudConfig.ShareAudience.POSSE, posse.getPluginMeta().getVersion()) != null) {
            return PlayerDots.NO_CIRCLES_CHECK;
        }
        try {
            // The interface as Posse's own class loader knows it, which is the key Posse registered it under.
            Class<?> type = Class.forName(serviceName, false, posse.getClass().getClassLoader());
            Method inSharedCircle = type.getMethod("inSharedCircle", Player.class, Player.class);
            RegisteredServiceProvider<?> registration = services.getRegistration(type);
            if (registration == null || registration.getPlugin() != posse) return null;
            return check(registration.getProvider(), inSharedCircle);
        } catch (ClassNotFoundException | NoSuchMethodException e) {
            return PlayerDots.NO_CIRCLES_CHECK;
        }
    }

    private static BiPredicate<Player, Player> check(Object service, Method inSharedCircle) {
        return (viewer, other) -> {
            try {
                return Boolean.TRUE.equals(inSharedCircle.invoke(service, viewer, other));
            } catch (IllegalAccessException | InvocationTargetException e) {
                throw new IllegalStateException("Posse's circles check failed", e);
            }
        };
    }
}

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

/**
 * Posse's ReachService, reached by reflection through the services manager. BlueMapMini has no compile or load-order
 * dependency on Posse: a load-order entry once made a loop between the two (see LoadOrderTest).
 */
final class PosseLink {
    private static final String SERVICE = "com.extantape.posse.api.ReachService";

    private PosseLink() {}

    /**
     * Posse's circle checks as they are right now: {@code circlesSetUp} (added in Posse 0.12.0) and the circles-only
     * {@code inSharedCircle} (added in 0.11.3). Chat's reach check isn't used for dots, because it also lets in anyone
     * in the same world.
     * <p>
     * Null if Posse is missing, disabled or not offering the service itself. {@link PosseCircles#TOO_OLD} if the
     * installed Posse lacks either check. Each answer throws if a call fails, and never turns a failure into a yes.
     */
    static PosseCircles find(PluginManager plugins, ServicesManager services) {
        return find(plugins, services, SERVICE);
    }

    /** The same under another interface name, so a test can stand in for an older Posse. */
    static PosseCircles find(PluginManager plugins, ServicesManager services, String serviceName) {
        Plugin posse = plugins.getPlugin("Posse");
        if (posse == null || !posse.isEnabled()) return null;
        if (ShareService.posseGuard(HudConfig.ShareAudience.POSSE, posse.getPluginMeta().getVersion()) != null) {
            return PosseCircles.TOO_OLD;
        }
        try {
            // The interface as Posse's own class loader knows it, which is the key Posse registered it under.
            Class<?> type = Class.forName(serviceName, false, posse.getClass().getClassLoader());
            Method setUp = type.getMethod("circlesSetUp");
            Method inSharedCircle = type.getMethod("inSharedCircle", Player.class, Player.class);
            RegisteredServiceProvider<?> registration = services.getRegistration(type);
            if (registration == null || registration.getPlugin() != posse) return null;
            Object service = registration.getProvider();
            if (service == null) return null;
            return new PosseCircles() {
                @Override
                public boolean circlesSetUp() {
                    return yes(setUp, service);
                }

                @Override
                public boolean inSharedCircle(Player viewer, Player other) {
                    return yes(inSharedCircle, service, viewer, other);
                }
            };
        } catch (ClassNotFoundException | NoSuchMethodException e) {
            return PosseCircles.TOO_OLD;
        }
    }

    /** Only a plain true is a yes. A failed call throws, so it can never be taken for one. */
    private static boolean yes(Method method, Object service, Object... args) {
        try {
            return Boolean.TRUE.equals(method.invoke(service, args));
        } catch (IllegalAccessException | InvocationTargetException | IllegalArgumentException e) {
            throw new IllegalStateException("Posse's " + method.getName() + " check failed", e);
        }
    }
}

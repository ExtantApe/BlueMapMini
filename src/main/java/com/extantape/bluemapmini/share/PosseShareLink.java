package com.extantape.bluemapmini.share;

import com.extantape.bluemapmini.config.HudConfig;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.ServicesManager;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * Posse's chat checks for shares ({@code maySpeak} and {@code mayReach} on its ReachService), reached by reflection
 * through the services manager, as {@code hud.PosseLink} does for dots. BlueMapMini filters a share with these itself,
 * before firing {@link com.extantape.bluemapmini.api.CoordinateShareEvent}, so a share never depends on Posse's
 * listener having run (K997).
 */
public final class PosseShareLink {
    private static final String SERVICE = "com.extantape.posse.api.ReachService";

    private PosseShareLink() {}

    /** Posse's checks, as the sender's side of a share asks them. Each answer throws if Posse can't give one. */
    public interface Reach {
        /** Whether the player may send anything at all where they are. */
        boolean maySpeak(Player sender);

        /** Whether what {@code from} sends may reach {@code to}. */
        boolean mayReach(Player from, Player to);

        /** Whether Posse is running with at least one circle. No circles means no share (K998). */
        boolean circlesSetUp();
    }

    /** Stands for an installed Posse older than 0.12.0, which can't say whether circles are set up. Says no to all. */
    public static final Reach TOO_OLD = new Reach() {
        @Override
        public boolean maySpeak(Player sender) {
            return false;
        }

        @Override
        public boolean mayReach(Player from, Player to) {
            return false;
        }

        @Override
        public boolean circlesSetUp() {
            return false;
        }

        @Override
        public String toString() {
            return "a Posse older than 0.12.0";
        }
    };

    /**
     * Posse's checks as they are right now, or null if they can't be used: Posse missing, disabled, older than 0.11.0
     * or with an unreadable version, not offering the service itself, or lacking a chat check. {@link #TOO_OLD} if it
     * has the chat checks but can't say whether circles are set up (before 0.12.0). Either means no share.
     */
    public static Reach find(PluginManager plugins, ServicesManager services) {
        return find(plugins, services, SERVICE);
    }

    /** The same under another interface name, so a test can stand in for a Posse that lacks a method. */
    static Reach find(PluginManager plugins, ServicesManager services, String serviceName) {
        Plugin posse = plugins.getPlugin("Posse");
        if (posse == null || !posse.isEnabled()) return null;
        if (ShareService.posseGuard(HudConfig.ShareAudience.POSSE, posse.getPluginMeta().getVersion()) != null) return null;
        try {
            // The interface as Posse's own class loader knows it, which is the key Posse registered it under.
            Class<?> type = Class.forName(serviceName, false, posse.getClass().getClassLoader());
            Method maySpeak = type.getMethod("maySpeak", Player.class);
            Method mayReach = type.getMethod("mayReach", Player.class, Player.class);
            Method circlesSetUp;
            try {
                circlesSetUp = type.getMethod("circlesSetUp");
            } catch (NoSuchMethodException e) {
                return TOO_OLD;
            }
            RegisteredServiceProvider<?> registration = services.getRegistration(type);
            if (registration == null || registration.getPlugin() != posse) return null;
            Object service = registration.getProvider();
            if (service == null) return null;
            return new Reach() {
                @Override
                public boolean maySpeak(Player sender) {
                    return yes(maySpeak, service, sender);
                }

                @Override
                public boolean mayReach(Player from, Player to) {
                    return yes(mayReach, service, from, to);
                }

                @Override
                public boolean circlesSetUp() {
                    return yes(circlesSetUp, service);
                }
            };
        } catch (ClassNotFoundException | NoSuchMethodException | LinkageError e) {
            return null;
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

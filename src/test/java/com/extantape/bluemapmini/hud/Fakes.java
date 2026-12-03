package com.extantape.bluemapmini.hud;

import java.lang.reflect.Proxy;
import java.util.Map;
import java.util.function.Function;

/** Stand-ins for Bukkit interfaces. A call that wasn't given an answer fails the test. */
public final class Fakes {
    private Fakes() {}

    public static <T> T fake(Class<T> type, String name, Map<String, Function<Object[], Object>> answers) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (self, method, args) -> {
            switch (method.getName()) {
                case "equals": return self == args[0];
                case "hashCode": return System.identityHashCode(self);
                case "toString": return name;
                default:
                    Function<Object[], Object> answer = answers.get(method.getName());
                    if (answer == null) throw new AssertionError("Unexpected call: " + name + "." + method.getName());
                    return answer.apply(args);
            }
        }));
    }
}

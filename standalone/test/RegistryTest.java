// SPDX-License-Identifier: LGPL-2.1-only
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
import net.neoforged.neoforge.registries.*;

public final class RegistryTest {
    private static void expect(Class<? extends RuntimeException> type, Runnable operation) {
        try {
            operation.run();
        } catch (RuntimeException e) {
            if (type.isInstance(e)) return;
            throw e;
        }
        throw new AssertionError("Expected " + type);
    }

    private static URL location(Class<?> type) {
        return type.getProtectionDomain().getCodeSource().getLocation();
    }

    public static void main(String[] args) throws Exception {
        // Fresh singleton for each failing bootstrap. Registration cannot reopen after failure.
        URL[] cp = {location(RegistryTest.class), location(Registries.class)};
        for (String scenario : Arrays.asList("cycle", "null", "late")) {
            try (URLClassLoader isolation = new URLClassLoader(cp, null)) {
                isolation.setDefaultAssertionStatus(true);
                isolation.loadClass("RegistryTest").getMethod("failedStartup", String.class).invoke(null, scenario);
            }
        }

        Registry<CharSequence> words = Registries.create("sample:words");
        DeferredRegister<CharSequence> a = DeferredRegister.create(words, "first");
        DeferredRegister<CharSequence> b = DeferredRegister.create(words, "second");
        expect(IllegalArgumentException.class, () -> Registries.create("bad"));
        expect(IllegalArgumentException.class, () -> Registries.create("sample:words"));
        expect(IllegalArgumentException.class, () -> DeferredRegister.create(words, "ABC"));
        expect(IllegalArgumentException.class, () -> a.register("sample:x", () -> "bad"));
        expect(IllegalArgumentException.class, () -> a.register("", () -> "bad"));
        AtomicInteger calls = new AtomicInteger();
        DeferredHolder<CharSequence, String> first = a.register("folder/a", () -> words.get("second:folder/a") + "!");
        DeferredHolder<CharSequence, String> second = b.register("folder/a", id -> {
            calls.incrementAndGet();
            return id;
        });
        expect(IllegalArgumentException.class, () -> DeferredRegister.create(words, "first").register("folder/a", () -> "bad"));
        assert calls.get() == 0 && !first.isBound() && !first.asOptional().isPresent();
        expect(IllegalStateException.class, first::get);
        expect(IllegalStateException.class, words::keySet);
        Registries.freeze();
        assert Registries.find(words.getName()).get() == words;
        assert first.get().equals("second:folder/a!");
        assert second.value() == words.get(second.getId());
        assert first.asOptional().get() == first.value();
        assert calls.get() == 1;
        assert new ArrayList<>(words.keySet()).equals(Arrays.asList(first.getId(), second.getId()));
        assert words.get("first:missing") == null;
        expect(UnsupportedOperationException.class, () -> a.getEntries().clear());
        expect(UnsupportedOperationException.class, () -> words.keySet().clear());
        expect(IllegalStateException.class, () -> b.register("late", () -> "bad"));
        expect(IllegalStateException.class, Registries::freeze);
        System.out.println("Registry tests passed");
    }

    public static void failedStartup(String scenario) {
        Registry<String> r = Registries.create("demo:strings");
        DeferredRegister<String> entries = DeferredRegister.create(r, "demo");
        DeferredHolder<String, String> early = entries.register("early", () -> "ok");
        entries.register("bad", () -> {
            if ("cycle".equals(scenario)) return r.get("demo:bad");
            if ("late".equals(scenario)) entries.register("late", () -> "oops");
            return null;
        });
        expect(IllegalStateException.class, Registries::freeze);
        assert !Registries.isFrozen() && !early.isBound();
        expect(IllegalStateException.class, early::get);
        expect(IllegalStateException.class, Registries::freeze);
    }
}

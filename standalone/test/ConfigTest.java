// SPDX-License-Identifier: LGPL-2.1-only
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class ConfigTest {
    public static void main(String[] args) throws Exception {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        ModConfigSpec.BooleanValue on = b.define("enabled", true);
        ModConfigSpec.IntValue count = b.push("ui").defineInRange("count", 2, 1, 5);
        ModConfigSpec.ConfigValue<String> title = b.define("title", "hello");
        b.pop();
        reject(() -> b.define("ui.title", "duplicate"));
        reject(() -> b.defineInRange("bad", 0, 1, 5));
        ModConfigSpec spec = b.build();
        Path dir = Files.createTempDirectory("neo18-test");
        Path file = dir.resolve("mod.properties");
        try {
            spec.load(file);
            assert on.get() && count.get() == 2 && title.get().equals("hello");
            reject(() -> count.set(6));
            Files.write(file, Arrays.asList("enabled=false", "ui.count=5", "extra=keep"), StandardCharsets.UTF_8);
            spec.load(file);
            assert !on.get() && count.get() == 5;
            title.set("Caf\u00e9=\nworld");
            spec.save(file);
            assert Files.readAllLines(file, StandardCharsets.UTF_8).contains("extra=keep");
            title.set("temp");
            spec.load(file);
            assert title.get().equals("Caf\u00e9=\nworld");
            for (String invalid : Arrays.asList("ui.count=9", "ui.count=a", "enabled=maybe")) {
                Files.write(file, Arrays.asList("enabled=true", invalid), StandardCharsets.UTF_8);
                try {
                    spec.load(file);
                    throw new AssertionError(invalid);
                } catch (IllegalArgumentException expected) {
                    assert !on.get() && count.get() == 5;
                }
            }
        } finally {
            Files.deleteIfExists(file);
            Files.delete(dir);
        }
        System.out.println("ConfigTest passed");
    }

    private static void reject(Runnable test) {
        try { test.run(); throw new AssertionError(); }
        catch (IllegalArgumentException expected) { }
    }
}

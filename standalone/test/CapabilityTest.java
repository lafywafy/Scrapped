// SPDX-License-Identifier: LGPL-2.1-only
import net.neoforged.neoforge.capabilities.Capability;

public final class CapabilityTest {
    public static void main(String[] args) {
        Capability<String> key = Capability.create("test:label", String.class);
        assert key == Capability.create("test:label", String.class);
        assert "test:label".equals(key.getName());
        try {
            Capability.create("test:label", Integer.class);
            throw new AssertionError("Type conflict accepted");
        } catch (IllegalArgumentException expected) {}
        try {
            Capability.create("invalid", String.class);
            throw new AssertionError("Bad name accepted");
        } catch (IllegalArgumentException expected) {}
        assert !key.getEntity(3, null).isPresent();
        Capability.Registration special = key.registerEntity(Number.class,
                (n, side) -> "north".equals(side) ? n.toString() : null);
        Capability.Registration general = key.registerEntity(Object.class, (entity, ctx) -> "fallback");
        assert key.getEntity(3, "north").get().equals("3");
        assert key.getEntity(3, null).get().equals("fallback");
        assert key.getEntity("string", "north").get().equals("fallback");
        assert !key.getLevel(3, null).isPresent();
        assert !key.getItem(3, null).isPresent();
        key.registerItem(Integer.class, (stack, ctx) -> "item");
        key.registerLevel(Integer.class, (level, ctx) -> "level");
        assert key.getLevel(3, null).get().equals("level");
        assert key.getItem(3, null).get().equals("item");
        special.close();
        special.close();
        assert key.getEntity(3, "north").get().equals("fallback");
        general.close();
        assert !key.getEntity(3, null).isPresent();
        System.out.println("CapabilityTest passed");
    }
}

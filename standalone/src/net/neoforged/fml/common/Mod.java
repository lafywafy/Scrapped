// SPDX-License-Identifier: LGPL-2.1-only
package net.neoforged.fml.common;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import net.neoforged.api.distmarker.Dist;

/** Entry point of a standalone 1.8 mod. Dependencies are required mod IDs. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface Mod {
    String value();
    String version() default "unspecified";
    String[] requires() default {};
    Dist[] dist() default { Dist.CLIENT, Dist.DEDICATED_SERVER };

    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.TYPE)
    @interface EventBusSubscriber {
        Dist[] value() default { Dist.CLIENT, Dist.DEDICATED_SERVER };
        String modid() default "";
        Bus bus() default Bus.FORGE;
        enum Bus { FORGE, GAME, MOD }
    }
}

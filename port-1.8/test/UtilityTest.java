// SPDX-License-Identifier: LGPL-2.1-only
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import net.neoforged.neoforge.common.util.*;

public final class UtilityTest {
    public static void main(String[] args) {
        if (!UtilityTest.class.desiredAssertionStatus()) throw new AssertionError("Run with -ea");
        AtomicInteger calls = new AtomicInteger();
        Lazy<Object> nullable = Lazy.of(() -> {
            calls.incrementAndGet();
            return null;
        });
        assert nullable.get() == null && nullable.get() == null && calls.get() == 1;
        try {
            NonNullLazy.of(nullable::get).get();
            throw new AssertionError("null accepted");
        } catch (NullPointerException expected) {
            assert calls.get() == 1;
        }

        calls.set(0);
        NonNullLazy<Integer> shared = NonNullLazy.concurrentOf(calls::incrementAndGet);
        assert IntStream.range(0, 1000).parallel().allMatch(i -> shared.get() == 1);
        assert calls.get() == 1;

        calls.set(0);
        LazyOptional<Integer> source = LazyOptional.of(calls::incrementAndGet);
        LazyOptional<Integer> doubled = source.lazyMap(x -> x * 2);
        assert source.isPresent() && doubled.isPresent() && calls.get() == 0;
        assert doubled.resolve().get() == 2;
        assert source.map(x -> x + 1).get() == 2;
        assert !source.filter(x -> x > 2).isPresent();
        assert calls.get() == 1;
        AtomicInteger events = new AtomicInteger();
        source.addListener(value -> {
            assert !value.isPresent();
            events.incrementAndGet();
        });
        source.invalidate();
        source.invalidate();
        assert events.get() == 1 && source.orElseGet(() -> 7) == 7;
        source.addListener(value -> events.incrementAndGet());
        assert events.get() == 2 && doubled.orElse(0) == 2;
        assert !LazyOptional.of(null).resolve().isPresent();

        TriPredicate<Integer, Integer, Integer> sum = (a, b, c) -> a + b == c;
        TriPredicate<Integer, Integer, Integer> fail = (a, b, c) -> {
            throw new AssertionError("Expected short circuit");
        };
        assert sum.or(fail).test(1, 2, 3);
        assert !sum.negate().and(fail).test(1, 2, 3);
        System.out.println("UtilityTest passed");
    }
}

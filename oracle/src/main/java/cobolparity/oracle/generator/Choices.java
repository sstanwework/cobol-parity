package cobolparity.oracle.generator;

import java.util.List;
import java.util.SplittableRandom;

/**
 * All randomness of the generator. Only {@code nextLong} and {@code split} of the JDK's generator are
 * used. Everything else is derived here, so that a seed keeps its meaning when the JDK changes how it
 * picks bounded numbers.
 */
final class Choices {
    private final SplittableRandom random;

    Choices(long seed) {
        this(new SplittableRandom(seed));
    }

    private Choices(SplittableRandom random) {
        this.random = random;
    }

    /** An independent source of choices. What is drawn from one does not shift the other. */
    Choices split() {
        return new Choices(random.split());
    }

    /** From 0 up to but not including {@code bound}. */
    int below(int bound) {
        if (bound <= 0) {
            throw new IllegalArgumentException("bound " + bound);
        }
        return (int) Long.remainderUnsigned(random.nextLong(), bound);
    }

    /** From {@code low} to {@code high}, both included. */
    int between(int low, int high) {
        return low + below(high - low + 1);
    }

    /** True once in {@code n} times on average. */
    boolean oneIn(int n) {
        return below(n) == 0;
    }

    <T> T pick(List<T> options) {
        return options.get(below(options.size()));
    }

    char pick(String characters) {
        return characters.charAt(below(characters.length()));
    }
}

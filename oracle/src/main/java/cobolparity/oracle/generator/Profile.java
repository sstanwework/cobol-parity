package cobolparity.oracle.generator;

import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

/** What generated programs are meant to find. */
public enum Profile {
    /** Differences in rare rules. Most statements come from passages that are written around these rules. */
    RULES(60),
    /**
     * Differences that take a long program. Every statement is drawn on its own, with no regard to how rare a rule is.
     * A program has paragraphs, and at least a third of the statements that its size allows.
     */
    REALISTIC(300);

    private final int defaultSize;

    Profile(int defaultSize) {
        this.defaultSize = defaultSize;
    }

    /** The size used when none is given. */
    public int defaultSize() {
        return defaultSize;
    }

    /** How the command line calls it. */
    public String word() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Optional<Profile> of(String word) {
        return Stream.of(values()).filter(profile -> profile.word().equals(word)).findFirst();
    }
}

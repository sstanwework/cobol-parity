package cobolparity.oracle.generator;

/**
 * What decides a generated program, besides its seed and the version of the generator.
 *
 * @param size the largest number of statements. The number of items grows with it
 */
public record Recipe(Profile profile, int size) {
    public static final Recipe DEFAULT = new Recipe(Profile.RULES, Profile.RULES.defaultSize());

    public Recipe {
        if (size < 1) {
            throw new IllegalArgumentException("size " + size);
        }
    }

    /** The options that ask for it on the command line, each with a space in front. */
    public String options() {
        return (profile == Profile.RULES ? "" : " --profile " + profile.word())
                + (size == profile.defaultSize() ? "" : " --size " + size);
    }

    @Override
    public String toString() {
        return (profile == Profile.RULES ? "" : "profile " + profile.word() + ", ") + "size " + size;
    }
}

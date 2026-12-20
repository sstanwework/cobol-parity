package cobolparity.oracle.fuzz;

/**
 * Something about a generated program that needs an explanation.
 *
 * @param signature tells findings of one kind apart, without names and numbers from the program. Two
 *     programs fail in the same way if they have the same kind and the same signature
 * @param explanation the details, with a line feed at the end
 */
public record Finding(Kind kind, String signature, String explanation) {

    /** In the order in which they are looked for. A program has at most one finding, the first. */
    public enum Kind {
        REJECTED_BY_FRONT_END("the front end rejects the program"),
        FAILED_ON_OUR_SIDE("our side throws an exception"),
        /** The program is not run by GnuCOBOL then, where it may not end either. */
        STOPPED_ON_OUR_SIDE("our side stops the program"),
        NOT_COMPILED_BY_GNUCOBOL("GnuCOBOL does not compile the program"),
        /** Our side does. */
        NOT_ENDED_BY_GNUCOBOL("GnuCOBOL does not get to the end of the program"),
        C_COMPILER_WARNING("the C compiler warns about the code GnuCOBOL generated"),
        GNUCOBOL_BUILDS_DIFFER("GnuCOBOL's own two builds of the program differ"),
        EXIT_CODE("the exit codes differ"),
        OUTPUT("the output differs"),
        STORED_BYTES("the stored bytes differ");

        private final String description;

        Kind(String description) {
            this.description = description;
        }

        public String description() {
            return description;
        }

        /** Whether the result may depend on what is in memory, so that there is no result to match. */
        public boolean dependsOnMemory() {
            return this == C_COMPILER_WARNING || this == GNUCOBOL_BUILDS_DIFFER;
        }
    }

    boolean sameFailureAs(Finding other) {
        return kind == other.kind && signature.equals(other.signature);
    }
}

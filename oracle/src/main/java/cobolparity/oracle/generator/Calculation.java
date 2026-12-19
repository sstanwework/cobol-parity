package cobolparity.oracle.generator;

import cobolparity.oracle.generator.SourceStatement.Receiver;
import java.util.List;
import java.util.Optional;

/** What an arithmetic statement works out. */
public sealed interface Calculation {

    /** The word the statement starts with. */
    String verb();

    /**
     * The part of ADD, SUBTRACT, MULTIPLY and DIVIDE that is not about the receivers.
     *
     * @param operands what stands behind the verb. Only ADD and SUBTRACT can have more than one
     * @param link {@code TO}, {@code FROM}, {@code BY} or {@code INTO}, or nothing for {@code ADD A B GIVING C}
     * @param other what stands behind the link when GIVING follows
     * @param remainder where the remainder of a division goes
     */
    record Listing(
            String verb, List<Term> operands, String link, Optional<Term> other, Optional<Receiver> remainder)
            implements Calculation {
        public Listing {
            operands = List.copyOf(operands);
        }

        /** Whether the receivers only get the result. Without GIVING they are operands too. */
        public boolean giving() {
            return link.isEmpty() || other.isPresent();
        }
    }

    /** The formula of a COMPUTE. */
    record Computed(Formula formula) implements Calculation {
        @Override
        public String verb() {
            return "COMPUTE";
        }
    }
}

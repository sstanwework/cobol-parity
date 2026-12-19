package cobolparity.oracle.generator;

import java.util.List;

/** A statement and its layout. */
public sealed interface SourceStatement {

    /** Whether a period follows. The printer always puts one behind the last statement. */
    boolean period();

    /** The layout of the tokens, in order. Tokens past the end of the list are plain. */
    List<Look> looks();

    SourceStatement with(boolean period, List<Look> looks);

    /**
     * @param operands literals and items
     * @param advancing {@code NO ADVANCING} with or without {@code WITH}, or nothing
     */
    record Display(List<Term> operands, String advancing, boolean period, List<Look> looks)
            implements SourceStatement {
        public Display {
            operands = List.copyOf(operands);
            looks = List.copyOf(looks);
        }

        @Override
        public Display with(boolean period, List<Look> looks) {
            return new Display(operands, advancing, period, looks);
        }
    }

    /** @param receivers names of items */
    record Move(Term sender, List<String> receivers, boolean period, List<Look> looks) implements SourceStatement {
        public Move {
            receivers = List.copyOf(receivers);
            looks = List.copyOf(looks);
        }

        @Override
        public Move with(boolean period, List<Look> looks) {
            return new Move(sender, receivers, period, looks);
        }
    }

    /**
     * An arithmetic statement. The printer adds its END- word if something behind it would otherwise belong to it.
     *
     * @param receivers at least one
     * @param phrases none, one, or one of each kind in either order
     * @param endWord whether the END- word is written even where it is not needed
     */
    record Arithmetic(
            Calculation calculation,
            List<Receiver> receivers,
            List<Phrase> phrases,
            boolean endWord,
            boolean period,
            List<Look> looks)
            implements SourceStatement {
        public Arithmetic {
            receivers = List.copyOf(receivers);
            phrases = List.copyOf(phrases);
            looks = List.copyOf(looks);
            if (phrases.stream().map(Phrase::negated).distinct().count() < phrases.size()) {
                throw new IllegalArgumentException("the same phrase twice");
            }
        }

        @Override
        public Arithmetic with(boolean period, List<Look> looks) {
            return new Arithmetic(calculation, receivers, phrases, endWord, period, looks);
        }

        public Arithmetic withCalculation(Calculation calculation) {
            return new Arithmetic(calculation, receivers, phrases, endWord, period, looks);
        }

        public Arithmetic withReceivers(List<Receiver> receivers) {
            return new Arithmetic(calculation, receivers, phrases, endWord, period, looks);
        }

        public Arithmetic withPhrases(List<Phrase> phrases) {
            return new Arithmetic(calculation, receivers, phrases, endWord, period, looks);
        }
    }

    /** An item that gets a result. */
    record Receiver(String item, boolean rounded) {}

    /**
     * {@code ON SIZE ERROR} or {@code NOT ON SIZE ERROR}.
     *
     * @param on whether the word ON is written
     * @param statements at least one. No period follows any of them, whatever they say themselves
     */
    record Phrase(boolean negated, boolean on, List<SourceStatement> statements) {
        public Phrase {
            statements = List.copyOf(statements);
            if (statements.isEmpty()) {
                throw new IllegalArgumentException("a phrase needs a statement");
            }
        }

        public String words() {
            return (negated ? "NOT " : "") + (on ? "ON " : "") + "SIZE ERROR";
        }
    }

    /** {@code STOP RUN}. */
    record Stop(boolean period, List<Look> looks) implements SourceStatement {
        public Stop {
            looks = List.copyOf(looks);
        }

        @Override
        public Stop with(boolean period, List<Look> looks) {
            return new Stop(period, looks);
        }
    }
}

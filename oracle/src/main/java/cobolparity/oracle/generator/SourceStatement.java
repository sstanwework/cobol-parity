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

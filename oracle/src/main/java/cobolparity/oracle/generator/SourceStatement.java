package cobolparity.oracle.generator;

import java.util.ArrayList;
import java.util.List;

/** A statement and its layout. */
public sealed interface SourceStatement {

    /** Whether a period follows. The printer always puts one behind the last statement. */
    boolean period();

    /** The layout of the tokens, in order. Tokens past the end of the list are plain. */
    List<Look> looks();

    SourceStatement with(boolean period, List<Look> looks);

    /** The lists of statements inside of this one, in source order. No period follows any of those statements. */
    default List<List<SourceStatement>> bodies() {
        return List.of();
    }

    /**
     * This statement with other bodies, as many as it has. A phrase, ELSE or WHEN OTHER without statements goes, and
     * any other body without statements gets a CONTINUE.
     */
    default SourceStatement withBodies(List<List<SourceStatement>> bodies) {
        return this;
    }

    private static List<SourceStatement> atLeastContinue(List<SourceStatement> body) {
        return body.isEmpty() ? List.of(new Continue(true, List.of())) : body;
    }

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

        @Override
        public List<List<SourceStatement>> bodies() {
            return phrases.stream().map(Phrase::statements).toList();
        }

        @Override
        public Arithmetic withBodies(List<List<SourceStatement>> bodies) {
            List<Phrase> changed = new ArrayList<>();
            for (int i = 0; i < phrases.size(); i++) {
                if (!bodies.get(i).isEmpty()) {
                    changed.add(new Phrase(phrases.get(i).negated(), phrases.get(i).on(), bodies.get(i)));
                }
            }
            return withPhrases(changed);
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

    /**
     * {@code IF}. The printer adds END-IF if something behind it would otherwise belong to it.
     *
     * @param then whether the word THEN is written
     * @param statements at least one
     * @param otherwise the statements behind ELSE, or none
     * @param endWord whether END-IF is written even where it is not needed
     */
    record If(
            SourceCondition condition,
            boolean then,
            List<SourceStatement> statements,
            List<SourceStatement> otherwise,
            boolean endWord,
            boolean period,
            List<Look> looks)
            implements SourceStatement {
        public If {
            statements = List.copyOf(statements);
            otherwise = List.copyOf(otherwise);
            looks = List.copyOf(looks);
            if (statements.isEmpty()) {
                throw new IllegalArgumentException("IF needs a statement");
            }
        }

        @Override
        public If with(boolean period, List<Look> looks) {
            return new If(condition, then, statements, otherwise, endWord, period, looks);
        }

        @Override
        public List<List<SourceStatement>> bodies() {
            return List.of(statements, otherwise);
        }

        @Override
        public If withBodies(List<List<SourceStatement>> bodies) {
            return new If(
                    condition, then, atLeastContinue(bodies.getFirst()), bodies.getLast(), endWord, period, looks);
        }

        public If withCondition(SourceCondition condition) {
            return new If(condition, then, statements, otherwise, endWord, period, looks);
        }
    }

    /**
     * {@code EVALUATE}. The printer adds END-EVALUATE if something behind it would otherwise belong to it.
     *
     * @param subjects at least one
     * @param whens at least one
     * @param other the statements behind WHEN OTHER, or none
     * @param endWord whether END-EVALUATE is written even where it is not needed
     */
    record Evaluate(
            List<Selection> subjects,
            List<When> whens,
            List<SourceStatement> other,
            boolean endWord,
            boolean period,
            List<Look> looks)
            implements SourceStatement {
        public Evaluate {
            subjects = List.copyOf(subjects);
            whens = List.copyOf(whens);
            other = List.copyOf(other);
            looks = List.copyOf(looks);
            if (subjects.isEmpty() || whens.isEmpty()) {
                throw new IllegalArgumentException("EVALUATE needs a subject and a WHEN");
            }
        }

        @Override
        public Evaluate with(boolean period, List<Look> looks) {
            return new Evaluate(subjects, whens, other, endWord, period, looks);
        }

        @Override
        public List<List<SourceStatement>> bodies() {
            List<List<SourceStatement>> bodies = new ArrayList<>(whens.stream().map(When::statements).toList());
            bodies.add(other);
            return bodies;
        }

        @Override
        public Evaluate withBodies(List<List<SourceStatement>> bodies) {
            List<When> changed = new ArrayList<>();
            for (int i = 0; i < whens.size(); i++) {
                changed.add(new When(whens.get(i).alternatives(), atLeastContinue(bodies.get(i))));
            }
            return new Evaluate(subjects, changed, bodies.getLast(), endWord, period, looks);
        }

        public Evaluate withSelections(List<Selection> subjects, List<When> whens) {
            return new Evaluate(subjects, whens, other, endWord, period, looks);
        }
    }

    /**
     * One WHEN, or several with only one list of statements.
     *
     * @param alternatives the objects of each WHEN, one for every subject
     * @param statements at least one
     */
    record When(List<List<Selection>> alternatives, List<SourceStatement> statements) {
        public When {
            alternatives = alternatives.stream().map(List::copyOf).toList();
            statements = List.copyOf(statements);
            if (alternatives.isEmpty() || statements.isEmpty()) {
                throw new IllegalArgumentException("WHEN needs objects and a statement");
            }
        }
    }

    /** {@code SET}. @param settings at least one */
    record Set(List<Setting> settings, boolean period, List<Look> looks) implements SourceStatement {
        public Set {
            settings = List.copyOf(settings);
            looks = List.copyOf(looks);
        }

        @Override
        public Set with(boolean period, List<Look> looks) {
            return new Set(settings, period, looks);
        }
    }

    /** {@code name... TO TRUE} or {@code TO FALSE}. @param names condition names, at least one */
    record Setting(List<String> names, boolean value) {
        public Setting {
            names = List.copyOf(names);
        }
    }

    /** {@code CONTINUE}. */
    record Continue(boolean period, List<Look> looks) implements SourceStatement {
        public Continue {
            looks = List.copyOf(looks);
        }

        @Override
        public Continue with(boolean period, List<Look> looks) {
            return new Continue(period, looks);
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

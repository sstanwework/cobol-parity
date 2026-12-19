package cobolparity.oracle.generator;

import cobolparity.oracle.generator.SourceStatement.Arithmetic;
import cobolparity.oracle.generator.SourceStatement.Phrase;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;

/** Statements together with the ones in their SIZE ERROR phrases. */
public final class Statements {
    private Statements() {}

    /** Visits every statement, each one before those in its phrases. */
    public static void visit(List<SourceStatement> statements, Consumer<SourceStatement> visitor) {
        for (SourceStatement statement : statements) {
            visitor.accept(statement);
            if (statement instanceof Arithmetic arithmetic) {
                arithmetic.phrases().forEach(phrase -> visit(phrase.statements(), visitor));
            }
        }
    }

    public static int count(List<SourceStatement> statements) {
        int[] count = {0};
        visit(statements, statement -> count[0]++);
        return count[0];
    }

    /**
     * Changes or removes every statement, each one before those in its phrases. A phrase that loses all of its
     * statements goes as well.
     */
    public static List<SourceStatement> changed(
            List<SourceStatement> statements, Function<SourceStatement, Optional<? extends SourceStatement>> change) {
        List<SourceStatement> changed = new ArrayList<>();
        for (SourceStatement statement : statements) {
            change.apply(statement).ifPresent(other ->
                    changed.add(other instanceof Arithmetic arithmetic ? withPhrases(arithmetic, change) : other));
        }
        return changed;
    }

    private static Arithmetic withPhrases(
            Arithmetic arithmetic, Function<SourceStatement, Optional<? extends SourceStatement>> change) {
        List<Phrase> phrases = new ArrayList<>();
        for (Phrase phrase : arithmetic.phrases()) {
            List<SourceStatement> statements = changed(phrase.statements(), change);
            if (!statements.isEmpty()) {
                phrases.add(new Phrase(phrase.negated(), phrase.on(), statements));
            }
        }
        return arithmetic.withPhrases(phrases);
    }
}

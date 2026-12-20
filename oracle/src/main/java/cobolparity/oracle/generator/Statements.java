package cobolparity.oracle.generator;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

/** Statements together with the ones inside of them, in phrases and branches. */
public final class Statements {
    private Statements() {}

    /** Visits every statement, each one before those inside of it. */
    public static void visit(List<SourceStatement> statements, Consumer<SourceStatement> visitor) {
        for (SourceStatement statement : statements) {
            visitor.accept(statement);
            statement.bodies().forEach(body -> visit(body, visitor));
        }
    }

    /** Whether the test holds for a statement, wherever it stands. */
    public static boolean any(List<SourceStatement> statements, Predicate<SourceStatement> test) {
        return statements.stream()
                .anyMatch(statement ->
                        test.test(statement) || statement.bodies().stream().anyMatch(body -> any(body, test)));
    }

    public static int count(List<SourceStatement> statements) {
        int[] count = {0};
        visit(statements, statement -> count[0]++);
        return count[0];
    }

    /** Changes or removes every statement, each one before those inside of it. */
    public static List<SourceStatement> changed(
            List<SourceStatement> statements, Function<SourceStatement, Optional<? extends SourceStatement>> change) {
        List<SourceStatement> changed = new ArrayList<>();
        for (SourceStatement statement : statements) {
            change.apply(statement).ifPresent(other -> {
                List<List<SourceStatement>> bodies = new ArrayList<>();
                other.bodies().forEach(body -> bodies.add(changed(body, change)));
                changed.add(other.withBodies(bodies));
            });
        }
        return changed;
    }
}

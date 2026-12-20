package cobolparity.oracle.coverage;

import cobolparity.engine.RunObserver;
import cobolparity.ir.ArithmeticStatement;
import cobolparity.ir.Compute;
import cobolparity.ir.DataItem;
import cobolparity.ir.DivideWithRemainder;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.Operation;
import cobolparity.ir.Operator;
import cobolparity.ir.SizeErrorPhrases;
import cobolparity.ir.Statement;
import cobolparity.ir.StopRun;
import cobolparity.ir.Update;
import cobolparity.runtime.Field;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Finds the rules about arithmetic while a program runs. */
final class ArithmeticRules implements RunObserver {
    private final WrittenStatements written;
    private final Findings findings;
    private final Map<String, Field> items = new HashMap<>();
    /** What the items held before the statement that is being calculated. */
    private State before;
    private final List<BigDecimal> literals = new ArrayList<>();

    ArithmeticRules(WrittenStatements written, Findings findings) {
        this.written = written;
        this.findings = findings;
    }

    @Override
    public void started(DataItem item, Field field) {
        items.put(item.name(), field);
    }

    @Override
    public void beforeStatement(Statement next) {
        WhatIf whatIf = findings.whatIf();
        if (next instanceof StopRun && whatIf.isInPhrase(next)) {
            State now = new State(items);
            findings.addIf(
                    Rule.SIZE_ERROR_STOP_RUN, () -> whatIf.matters(now, List.of(), now, whatIf.behind(next)));
        }
        if (next instanceof ArithmeticStatement) {
            before = new State(items);
            literals.clear();
        }
    }

    @Override
    public void literalRead(NumericLiteral literal, BigDecimal number) {
        literals.add(number);
    }

    @Override
    public void calculated(ArithmeticStatement statement, boolean sizeError) {
        Calculation.Step step = new Calculation.Step(statement, before, literals);
        Calculation actual = new Calculation(step).run();
        if (!actual.state.holdsTheSameAs(new State(items)) || actual.hasPhrases() && actual.sizeError() != sizeError) {
            throw new IllegalStateException("the engine has carried out line " + statement.line() + " in another way");
        }
        for (WithoutRule other : WithoutRule.ALL) {
            findings.addIf(other.rule(), () -> {
                if (!canShow(other.rule(), statement)) {
                    return false;
                }
                Calculation result = other.calculation().apply(step).run();
                return matters(actual, result.state, result.phrase());
            });
        }
        findings.addIf(written.subtractsSeveral(statement), Rule.SUBTRACT_ONE_BY_ONE);
        findings.addIf(written.isTight(statement), Rule.COMPUTE_SPACING);
        findings.addIf(Rule.SIZE_ERROR_PHRASES, () -> matters(actual, actual.state, List.of()));
        findings.addIf(Rule.SIZE_ERROR_NESTED, () -> {
            SizeErrorPhrases phrases = outsideIn(statement.phrases());
            return matters(actual, actual.state, sizeError ? phrases.onSizeError() : phrases.notOnSizeError());
        });
    }

    /** Whether the run ends in another way when {@code phrase} runs now, with {@code other} in the items. */
    private boolean matters(Calculation actual, State other, List<Statement> phrase) {
        List<Statement> behind = findings.whatIf().behind(actual.step.statement());
        return findings.whatIf().matters(
                actual.state, WhatIf.together(actual.phrase(), behind), other, WhatIf.together(phrase, behind));
    }

    /** Whether a statement has the form that a rule is about. */
    private boolean canShow(Rule rule, ArithmeticStatement statement) {
        return switch (rule) {
            case GIVING -> written.hasGiving(statement);
            case REMAINDER_NOT_ROUNDED -> written.roundsRemainder(statement);
            case COMPUTE_ORDER -> written.needsOrder(statement);
            case COMPUTE_CONSTANTS -> written.hasWorkedOut(statement);
            // Without it, A / 0 would not give anything else.
            case COMPUTE_SIZE_ERROR -> statement instanceof Compute compute
                    && !(compute.expression() instanceof Operation last && last.operator() == Operator.DIVIDE);
            default -> true;
        };
    }

    /**
     * The phrases of a statement if a phrase belonged to the first statement that can take it, not to the last one. So
     * the last statement of a phrase loses one of its own.
     */
    private static SizeErrorPhrases outsideIn(SizeErrorPhrases phrases) {
        if (phrases.notOnSizeError().isEmpty() && endsWithPhrases(phrases.onSizeError())) {
            SizeErrorPhrases inner = ((ArithmeticStatement) phrases.onSizeError().getLast()).phrases();
            SizeErrorPhrases left = new SizeErrorPhrases(inner.onSizeError(), List.of());
            return new SizeErrorPhrases(withLast(phrases.onSizeError(), left), inner.notOnSizeError());
        }
        if (phrases.onSizeError().isEmpty() && endsWithPhrases(phrases.notOnSizeError())) {
            SizeErrorPhrases inner = ((ArithmeticStatement) phrases.notOnSizeError().getLast()).phrases();
            SizeErrorPhrases left = new SizeErrorPhrases(List.of(), inner.notOnSizeError());
            return new SizeErrorPhrases(inner.onSizeError(), withLast(phrases.notOnSizeError(), left));
        }
        return phrases;
    }

    private static boolean endsWithPhrases(List<Statement> statements) {
        return !statements.isEmpty()
                && statements.getLast() instanceof ArithmeticStatement last
                && !last.phrases().equals(SizeErrorPhrases.NONE);
    }

    private static List<Statement> withLast(List<Statement> statements, SizeErrorPhrases phrases) {
        List<Statement> changed = new ArrayList<>(statements);
        changed.set(changed.size() - 1, switch ((ArithmeticStatement) statements.getLast()) {
            case Update s ->
                    new Update(s.operator(), s.operand(), s.receivers(), phrases, s.line());
            case Compute s -> new Compute(s.expression(), s.receivers(), phrases, s.line());
            case DivideWithRemainder s -> new DivideWithRemainder(
                    s.dividend(), s.divisor(), s.quotient(), s.remainder(), phrases, s.line());
        });
        return changed;
    }
}

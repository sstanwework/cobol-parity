package cobolparity.oracle.coverage;

import cobolparity.ir.ArithmeticStatement;
import cobolparity.ir.Compute;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.Operation;
import cobolparity.ir.Operator;
import cobolparity.ir.Statement;
import cobolparity.ir.StopRun;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Finds the rules about arithmetic while a program runs. */
final class ArithmeticRules extends RuleFinder {
    private final WrittenStatements written;
    /** What the items held before the statement that is being calculated. Empty if it is not looked at. */
    private Optional<State> before = Optional.empty();
    private final List<BigDecimal> literals = new ArrayList<>();

    ArithmeticRules(WrittenStatements written, Findings findings) {
        super(findings);
        this.written = written;
    }

    @Override
    void next(Statement statement, boolean isLookedAt) {
        if (statement instanceof StopRun && whatIf.surroundings().isInPhrase(statement)) {
            findings.addIf(
                    Rule.SIZE_ERROR_STOP_RUN,
                    () -> whatIf.matters(now(), whatIf.atTheEnd(), now(), whatIf.behind(statement)));
        }
        if (statement instanceof ArithmeticStatement) {
            before = isLookedAt ? Optional.of(now()) : Optional.empty();
            literals.clear();
        }
    }

    @Override
    public void literalRead(NumericLiteral literal, BigDecimal number) {
        literals.add(number);
    }

    @Override
    public void calculated(ArithmeticStatement statement, boolean sizeError) {
        if (before.isEmpty()) {
            return;
        }
        Calculation.Step step = new Calculation.Step(statement, before.get(), literals);
        Calculation actual = new Calculation(step).run();
        if (!actual.state.holdsTheSameAs(now()) || actual.hasPhrases() && actual.sizeError() != sizeError) {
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
    }

    /** Whether the run ends in another way when {@code phrase} runs now, with {@code other} in the items. */
    private boolean matters(Calculation actual, State other, List<Statement> phrase) {
        ArithmeticStatement statement = actual.step.statement();
        return whatIf.matters(
                actual.state,
                whatIf.startOf(actual.phrase(), statement),
                other,
                whatIf.startOf(phrase, statement));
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
}

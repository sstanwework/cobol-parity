package cobolparity.oracle.coverage;

import cobolparity.engine.RunObserver;
import cobolparity.ir.AlphanumericLiteral;
import cobolparity.ir.AlphanumericType;
import cobolparity.ir.ArithmeticStatement;
import cobolparity.ir.Choice;
import cobolparity.ir.Continue;
import cobolparity.ir.ControlStatement;
import cobolparity.ir.DataItem;
import cobolparity.ir.DataReference;
import cobolparity.ir.Display;
import cobolparity.ir.Move;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.NumericType;
import cobolparity.ir.Operand;
import cobolparity.ir.Program;
import cobolparity.ir.Statement;
import cobolparity.ir.StopRun;
import cobolparity.runtime.Field;
import cobolparity.runtime.Numbers;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Finds the rules about DISPLAY, about start values and about the end of a run. Call {@link #finished} after the run.
 */
final class RunRules implements RunObserver {
    private static final String KEPT_IN_FRACTION = "0123456789+-,/B";

    private final Program program;
    private final Findings findings;
    private final Map<String, Field> items = new HashMap<>();
    /** What the displayed operand held before. */
    private byte[] before;
    private boolean started;
    private boolean stopped;
    private boolean lineOpen;

    RunRules(Program program, Findings findings) {
        this.program = program;
        this.findings = findings;
    }

    @Override
    public void started(DataItem item, Field field) {
        items.put(item.name(), field);
    }

    @Override
    public void beforeStatement(Statement statement) {
        if (!started) {
            started = true;
            ValueRules.find(program, new State(items), findings);
        }
        switch (statement) {
            case Display display -> {
                lineOpen = !display.advancing();
                findings.add(lineOpen ? Rule.OUTPUT_NO_ADVANCING : Rule.OUTPUT_LINE);
            }
            case StopRun stop -> stops(stop);
            case Move move -> {}
            case ArithmeticStatement arithmetic -> {}
            case Choice choice -> {}
            case ControlStatement control -> {}
            case Continue nothing -> {}
        }
    }

    private void stops(StopRun stop) {
        stopped = true;
        findings.add(Rule.END_STOP_RUN);
        State now = new State(items);
        if (findings.whatIf().hasNext(stop)) {
            findings.addIf(Rule.END_AFTER_STOP_RUN,
                    () -> findings.whatIf().matters(now, List.of(), now, findings.whatIf().behind(stop)));
        }
    }

    void finished() {
        findings.addIf(lineOpen, Rule.OUTPUT_OPEN_LINE);
        findings.addIf(!stopped, Rule.END_NO_STOP_RUN);
    }

    @Override
    public void beforeDisplay(Operand operand, Field field) {
        before = field.bytes();
    }

    @Override
    public void afterDisplay(Operand operand, Field field, byte[] shown) {
        switch (operand) {
            case AlphanumericLiteral text -> {}
            case NumericLiteral number -> literalDisplayed(number, Bytes.ascii(shown));
            case DataReference item -> {
                switch (field.type()) {
                    case AlphanumericType type -> findings.addIf(Bytes.last(before) == ' ', Rule.DISPLAY_TEXT);
                    case NumericType type -> numberDisplayed(type, shown);
                }
            }
        }
    }

    private void literalDisplayed(NumericLiteral number, String shown) {
        BigDecimal value = Numbers.read(Field.of(number));
        boolean negativeZero = value.signum() == 0 && number.sign() == NumericLiteral.Sign.MINUS;
        findings.addIf(negativeZero, Rule.DISPLAY_NEGATIVE_ZERO);
        // The usual way to write the number, without a zero or a plus that says nothing.
        String plain = value.stripTrailingZeros().toPlainString();
        findings.addIf(!shown.equals(negativeZero ? "+" + plain : plain), Rule.DISPLAY_NUMBER_LITERAL);
    }

    private void numberDisplayed(NumericType type, byte[] shown) {
        int point = type.digits() - type.scale();
        findings.addIf(type.signed(), Rule.DISPLAY_SIGNED);
        findings.addIf(!type.signed() && point > 1 && before[0] == '0', Rule.DISPLAY_UNSIGNED);
        findings.addIf(type.scale() > 0, Rule.DISPLAY_POINT);
        for (int i = 0; i < before.length; i++) {
            boolean kept = i < point || KEPT_IN_FRACTION.indexOf(before[i]) >= 0;
            if (Bytes.isDigit(before[i])) {
                continue;
            }
            if (type.signed() && i == before.length - 1 && before[i] != ' ') {
                // Behind the point, most bytes would be shown as 0 anyway.
                findings.addIf(Bytes.canBeNoDigit(before[i]) && kept, Rule.DISPLAY_BAD_SIGN);
            } else {
                findings.addIf(i < point, Rule.DISPLAY_BAD_BYTE);
                findings.addIf(!kept, Rule.DISPLAY_BAD_FRACTION);
            }
        }
        findings.addIf(type.signed() && shown[0] == '-' && Bytes.ascii(before).matches("[^1-9]*[^0-9][^1-9]*p"),
                Rule.DISPLAY_BAD_ZERO);
    }
}

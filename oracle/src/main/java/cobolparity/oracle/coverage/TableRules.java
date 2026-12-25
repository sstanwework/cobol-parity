package cobolparity.oracle.coverage;

import cobolparity.engine.Detour;
import cobolparity.engine.RunStoppedException;
import cobolparity.engine.WorkingStorage;
import cobolparity.ir.AlphanumericLiteral;
import cobolparity.ir.Condition;
import cobolparity.ir.DataItem;
import cobolparity.ir.DataReference;
import cobolparity.ir.DataType;
import cobolparity.ir.Display;
import cobolparity.ir.FigurativeConstant;
import cobolparity.ir.Initialize;
import cobolparity.ir.Move;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.NumericType;
import cobolparity.ir.Operand;
import cobolparity.ir.Sender;
import cobolparity.ir.Statement;
import cobolparity.ir.Times;
import cobolparity.engine.OpenPerform;
import cobolparity.oracle.coverage.Places.Pinned;
import cobolparity.oracle.coverage.Places.Reading;
import cobolparity.runtime.DisplayText;
import cobolparity.runtime.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Finds the rules about subscripts, reference modification, INITIALIZE and qualified names while a program runs. It
 * carries out each MOVE and INITIALIZE again on a state of its own, as the engine does, and once more without a rule;
 * a DISPLAY it shows again. It looks only at those statements, so it finds fewer programs than exercise the rules.
 */
final class TableRules extends RuleFinder {
    private final Places places;

    // The MOVE that runs now
    private Move move;
    private boolean isMoveLookedAt;
    private int receiversDone;
    /** The items before the MOVE found its sender. */
    private State beforeMove;

    // The DISPLAY that runs now
    private int line;
    private boolean isDisplayLookedAt;
    /** The items before the operand that is shown now was found. */
    private State beforeOperand;

    // The INITIALIZE that ran last, until the run gets to its next step
    private Initialize initialize;
    private boolean isInitializeLookedAt;
    private State beforeInitialize;
    private Detour atInitialize;

    TableRules(Findings findings) {
        super(findings);
        this.places = whatIf.places();
    }

    @Override
    void next(Statement statement, boolean isLookedAt) {
        initialized();
        switch (statement) {
            case Move next -> {
                move = next;
                isMoveLookedAt = isLookedAt;
                receiversDone = 0;
                beforeMove = now();
            }
            case Display display -> {
                line = display.line();
                isDisplayLookedAt = isLookedAt;
                beforeOperand = now();
            }
            case Initialize next -> {
                initialize = next;
                isInitializeLookedAt = isLookedAt;
                beforeInitialize = now();
                atInitialize = whatIf.now();
            }
            default -> {}
        }
    }

    // The steps that can follow an INITIALIZE. The items are as it left them at each of these.

    @Override
    public void beforeTest(Condition condition) {
        initialized();
    }

    @Override
    public void beforeTest(Times loop, int counter) {
        initialized();
    }

    @Override
    public void opened(OpenPerform perform) {
        initialized();
    }

    @Override
    public void atEnd(int position) {
        initialized();
    }

    // MOVE

    /** A way to carry out a MOVE. */
    private enum Way {
        AS_THE_ENGINE,
        /** As the engine, with subscripts, starts and lengths read without subscript-bytes. */
        BAD_BYTES_AS_ZERO,
        /** As the engine, with subscripts and starts read without element-subscript. */
        ELEMENT_AS_ITEM,
        /** Every receiver is found before the first one is stored. */
        RECEIVERS_FIRST,
        /** The sender is read again for each receiver, also when it has subscripts or a part. */
        SENDER_READ_AGAIN,
        /** A receiver with a part of length 0 gets nothing, also when its item has one byte. */
        NOTHING_INTO_NO_LENGTH,
        /** A part of a numeric item is an unsigned number of its length. */
        PART_OF_NUMBER_AS_NUMBER,
        /** One of the items is another one with the same name, in another group. */
        NAMESAKE;

        /** The rule without which the MOVE would go this way. */
        Rule rule() {
            return switch (this) {
                case AS_THE_ENGINE -> throw new IllegalStateException("the engine follows every rule");
                case BAD_BYTES_AS_ZERO -> Rule.SUBSCRIPT_BYTES;
                case ELEMENT_AS_ITEM -> Rule.ELEMENT_SUBSCRIPT;
                case RECEIVERS_FIRST -> Rule.RECEIVERS_IN_ORDER;
                case SENDER_READ_AGAIN -> Rule.MOVE_ELEMENT_TO_SEVERAL;
                case NOTHING_INTO_NO_LENGTH -> Rule.LENGTH_ZERO_ONE_BYTE;
                case PART_OF_NUMBER_AS_NUMBER -> Rule.REFERENCE_MODIFICATION;
                case NAMESAKE -> Rule.QUALIFIED_NAMES;
            };
        }

        Reading reading() {
            return switch (this) {
                case BAD_BYTES_AS_ZERO -> Reading.BAD_BYTES_AS_ZERO;
                case ELEMENT_AS_ITEM -> Reading.ELEMENT_AS_ITEM;
                default -> Reading.AS_THE_ENGINE;
            };
        }
    }

    @Override
    public void afterMove(Sender sender, DataReference receiver) {
        receiversDone++;
        if (receiversDone < move.receivers().size()) {
            return;
        }
        State after = now();
        State carried = carried(Way.AS_THE_ENGINE, -1, "");
        if (!carried.holdsTheSameAs(after)) {
            throw new IllegalStateException("the MOVE on line " + move.line() + " was carried out in another way");
        }
        if (!isMoveLookedAt) {
            return;
        }
        for (Way way : Way.values()) {
            if (way == Way.NAMESAKE) {
                namesakesMoved(after);
            } else if (way != Way.AS_THE_ENGINE) {
                findings.addIf(way.rule(), () -> matters(after, () -> carried(way, -1, "")));
            }
        }
    }

    /** Tries the sender and each receiver as another item with its name. */
    private void namesakesMoved(State after) {
        List<Sender> operands = new ArrayList<>();
        operands.add(move.sender());
        operands.addAll(move.receivers());
        for (int i = 0; i < operands.size(); i++) {
            if (operands.get(i) instanceof DataReference item) {
                int which = i - 1;
                places.namesake(item).ifPresent(name -> findings.addIf(
                        Rule.QUALIFIED_NAMES, () -> matters(after, () -> carried(Way.NAMESAKE, which, name))));
            }
        }
    }

    private interface Carrying {
        State carry();
    }

    /** Whether the run ends in another way behind the MOVE if it is carried out in another way. */
    private boolean matters(State after, Carrying otherwise) {
        State other;
        try {
            other = otherwise.carry();
        } catch (RunStoppedException | Places.TooFar e) {
            return true;
        }
        int behind = whatIf.behind(move);
        return !other.holdsTheSameAs(after) && whatIf.matters(after, behind, other, behind);
    }

    /**
     * Carries out the MOVE on a state of its own, starting from the items it found.
     *
     * @param renamed for {@link Way#NAMESAKE}, the operand that names another item: -1 for the sender, otherwise the
     *     number of the receiver
     * @param otherName the name of the other item
     */
    private State carried(Way way, int renamed, String otherName) {
        State items = beforeMove.copy();
        Sender sender = move.sender();
        Sender found = sender;
        Optional<Field> from;
        if (sender instanceof DataReference item) {
            DataReference named = way == Way.NAMESAKE && renamed == -1 ? renamed(item, otherName) : item;
            DataReference pinned = pin(items, named, way);
            found = pinned;
            from = Optional.of(items.field(pinned));
        } else {
            from = items.find(sender);
        }
        boolean copies = WorkingStorage.copiesSender(sender, move.receivers().size()) && way != Way.SENDER_READ_AGAIN;
        Optional<Field> copy = copies ? from.map(State::copy) : Optional.empty();
        List<DataReference> receivers = new ArrayList<>();
        for (int i = 0; i < move.receivers().size(); i++) {
            DataReference receiver = move.receivers().get(i);
            receivers.add(way == Way.NAMESAKE && renamed == i ? renamed(receiver, otherName) : receiver);
        }
        if (way == Way.RECEIVERS_FIRST) {
            receivers.replaceAll(receiver -> pin(items, receiver, way));
        }
        for (DataReference receiver : receivers) {
            DataReference pinned = pin(items, receiver, way);
            Field to = items.field(pinned);
            if (way == Way.NOTHING_INTO_NO_LENGTH && pinned.part().isPresent() && to.type().length() == 0) {
                continue;
            }
            if (way == Way.PART_OF_NUMBER_AS_NUMBER
                    && !(sender instanceof FigurativeConstant)
                    && to.type().length() > 0
                    && (isPartOfNumber(found) || isPartOfNumber(pinned))) {
                to.store(movedAsNumbers(found, copy.orElse(from.orElseThrow()), copy.isPresent(), to, pinned));
                continue;
            }
            items.move(found, from, copy, pinned);
        }
        return items;
    }

    private static DataReference renamed(DataReference reference, String name) {
        return new DataReference(name, reference.subscripts(), reference.part());
    }

    /** Pins a reference, and notes the rules that need no other run. */
    private DataReference pin(State items, DataReference reference, Way way) {
        Pinned pinned = places.pinned(items, reference, way.reading());
        if (way == Way.AS_THE_ENGINE) {
            noted(pinned);
        }
        return pinned.reference();
    }

    /** Without these rules, the engine would stop the run here. */
    private void noted(Pinned pinned) {
        findings.addIf(pinned.outsideItsTable(), Rule.SUBSCRIPTS);
        findings.addIf(pinned.noLength(), Rule.LENGTH_ZERO);
    }

    private boolean isPartOfNumber(Sender operand) {
        return operand instanceof DataReference item
                && item.part().isPresent()
                && places.itemOf(item).type() instanceof NumericType;
    }
    /**
     * What a receiver would get if a part of a numeric item were an unsigned number of its length.
     *
     * @param found the sender, pinned if it is an item
     * @param from where the sender was found, or the copy of it that each receiver gets
     */
    private byte[] movedAsNumbers(Sender found, Field from, boolean copied, Field to, DataReference receiver) {
        DataType type = isPartOfNumber(receiver) ? asNumber(to.type()) : to.type();
        Field target = new Field(new byte[type.length()], 0, type);
        switch (found) {
            case DataReference item -> {
                Field source = isPartOfNumber(item) ? new Field(from.bytes(), 0, asNumber(from.type())) : from;
                if (copied) {
                    cobolparity.runtime.Move.moveCopy(source, target);
                } else {
                    cobolparity.runtime.Move.move(source, target);
                }
            }
            case AlphanumericLiteral literal -> cobolparity.runtime.Move.moveLiteral(from, target);
            case NumericLiteral literal -> cobolparity.runtime.Move.moveLiteral(from, target);
            case FigurativeConstant constant -> throw new IllegalArgumentException("no part: " + constant);
        }
        return target.bytes();
    }

    private static DataType asNumber(DataType type) {
        return type.length() == 0 ? type : new NumericType(type.length(), 0, false);
    }

    // DISPLAY

    @Override
    public void beforeDisplay(Operand operand, Field field) {
        if (!(operand instanceof DataReference item)) {
            return;
        }
        State after = now();
        State items = beforeOperand.copy();
        Pinned pinned = places.pinned(items, item, Reading.AS_THE_ENGINE);
        noted(pinned);
        if (!items.holdsTheSameAs(after) || !Arrays.equals(items.bytes(pinned.reference()), field.bytes())) {
            throw new IllegalStateException("an operand of the DISPLAY on line " + line + " was found elsewhere");
        }
        byte[] shown = DisplayText.of(State.copy(field));
        if (isPartOfNumber(item) && field.type().length() > 0) {
            // Shown as an unsigned number, it has the same length. Nothing else changes, so the output differs.
            byte[] number = DisplayText.of(new Field(field.bytes(), 0, asNumber(field.type())));
            findings.addIf(number.length == shown.length && !Arrays.equals(number, shown), Rule.REFERENCE_MODIFICATION);
        }
        if (!isDisplayLookedAt) {
            return;
        }
        findings.addIf(Rule.SUBSCRIPT_BYTES, () -> showsOtherwise(item, Reading.BAD_BYTES_AS_ZERO, shown));
        findings.addIf(Rule.ELEMENT_SUBSCRIPT, () -> showsOtherwise(item, Reading.ELEMENT_AS_ITEM, shown));
        places.namesake(item).ifPresent(name -> findings.addIf(
                Rule.QUALIFIED_NAMES,
                () -> showsOtherwise(renamed(item, name), Reading.AS_THE_ENGINE, shown)));
    }

    @Override
    public void afterDisplay(Operand operand, Field field, byte[] shown) {
        beforeOperand = now();
    }

    /**
     * Whether the DISPLAY would show something else of the same length. Then the run ends in another way, whatever
     * comes after and whatever the items hold then: what it has shown so far is the same, and this differs.
     */
    private boolean showsOtherwise(DataReference operand, Reading reading, byte[] shown) {
        State items = beforeOperand.copy();
        byte[] other;
        try {
            other = DisplayText.of(State.copy(items.field(places.pinned(items, operand, reading).reference())));
        } catch (RunStoppedException | Places.TooFar e) {
            return true;
        }
        return other.length == shown.length && !Arrays.equals(other, shown);
    }

    // INITIALIZE

    /** How INITIALIZE sets the items below the one it names. */
    private enum Setting {
        /** As the engine: no FILLER, no redefinition, and the first occurrence of a table copied over the others. */
        AS_THE_ENGINE,
        /** FILLER and redefinitions too. */
        EVERYTHING,
        /** Each occurrence of a table on its own. */
        EACH_OCCURRENCE
    }

    /** Looks at the INITIALIZE that ran last, now that the items are as it left them. */
    private void initialized() {
        if (initialize == null) {
            return;
        }
        Initialize statement = initialize;
        initialize = null;
        State after = now();
        if (!initialized(statement, Setting.AS_THE_ENGINE).holdsTheSameAs(after)) {
            throw new IllegalStateException(
                    "the INITIALIZE on line " + statement.line() + " was carried out in another way");
        }
        if (!isInitializeLookedAt) {
            return;
        }
        Detour at = atInitialize;
        int behind = whatIf.behind(statement);
        findings.addIf(Rule.INITIALIZE, () -> {
            State other = initialized(statement, Setting.EVERYTHING);
            return !other.holdsTheSameAs(after) && whatIf.matters(at.at(behind).holding(other.bytes()), at);
        });
        findings.addIf(Rule.INITIALIZE_TABLE_WITH_FILLER, () -> {
            State other = initialized(statement, Setting.EACH_OCCURRENCE);
            return !other.holdsTheSameAs(after) && whatIf.matters(at.at(behind).holding(other.bytes()), at);
        });
    }

    /** Carries out the INITIALIZE on a state of its own. Each operand is found when its turn comes. */
    private State initialized(Initialize statement, Setting setting) {
        State items = beforeInitialize.copy();
        for (DataReference operand : statement.items()) {
            Pinned pinned = places.pinned(items, operand, Reading.AS_THE_ENGINE);
            if (setting == Setting.AS_THE_ENGINE) {
                noted(pinned);
            }
            Field field = items.field(pinned.reference());
            if (operand.part().isPresent()) {
                cobolparity.runtime.Move.moveSpaces(field);
                continue;
            }
            byte[] bytes = field.bytes();
            set(places.itemOf(operand), bytes, 0, setting);
            field.store(bytes);
        }
        return items;
    }

    /**
     * Sets one occurrence of an item, with everything below it.
     *
     * @param bytes the bytes of the item that INITIALIZE names
     * @param at where the occurrence starts in them
     */
    private static void set(DataItem item, byte[] bytes, int at, Setting setting) {
        if (item.items().isEmpty()) {
            Field field = new Field(bytes, at, item.type());
            if (item.type() instanceof NumericType) {
                cobolparity.runtime.Move.moveZeros(field);
            } else {
                cobolparity.runtime.Move.moveSpaces(field);
            }
            return;
        }
        int shift = at - item.offset();
        for (DataItem below : item.items()) {
            if (setting != Setting.EVERYTHING && (below.redefines() || !isSet(below))) {
                continue;
            }
            int first = below.offset() + shift;
            int size = below.type().length();
            int occurrences = below.occurs().orElse(1);
            if (setting == Setting.AS_THE_ENGINE) {
                set(below, bytes, first, setting);
                for (int i = 1; i < occurrences; i++) {
                    System.arraycopy(bytes, first, bytes, first + i * size, size);
                }
            } else {
                for (int i = 0; i < occurrences; i++) {
                    set(below, bytes, first + i * size, setting);
                }
            }
        }
    }

    /** Whether INITIALIZE sets anything in an item: an elementary item with a name, or a group with one below it. */
    private static boolean isSet(DataItem item) {
        if (item.items().isEmpty()) {
            return !item.name().equals(DataItem.FILLER);
        }
        return item.items().stream().anyMatch(below -> !below.redefines() && isSet(below));
    }
}

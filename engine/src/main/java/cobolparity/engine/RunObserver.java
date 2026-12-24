package cobolparity.engine;

import cobolparity.ir.ArithmeticStatement;
import cobolparity.ir.Condition;
import cobolparity.ir.DataItem;
import cobolparity.ir.DataReference;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.Operand;
import cobolparity.ir.Operator;
import cobolparity.ir.Receiver;
import cobolparity.ir.Sender;
import cobolparity.ir.Statement;
import cobolparity.ir.Times;
import cobolparity.runtime.Field;
import java.math.BigDecimal;
import java.util.Optional;

/**
 * Watches a run. It sees what happens in the order it happens, and cannot change it: a {@link Field} can
 * only be read from here.
 */
public interface RunObserver {
    /** Watches nothing. */
    RunObserver NONE = new RunObserver() {};

    /**
     * A record has its start values. Called for every record, in source order, before the first statement.
     *
     * @param item the item at level 01 or 77 that the record starts with
     * @param field all the bytes of the record in storage: with the type of the item if no other item redefines it, and
     *     as a group otherwise. It stays valid, and always shows what the record holds by then
     */
    default void started(DataItem item, Field field) {}

    /** {@code statement} is about to run. Called for the statements of SIZE ERROR phrases as well. */
    default void beforeStatement(Statement statement) {}

    /** A condition of an IF, an EVALUATE or a loop is about to be tested. */
    default void beforeTest(Condition condition) {}

    /**
     * The count of a loop has been read.
     *
     * @param counter the number of the counter that holds it, as in {@link Detour#counters}
     */
    default void counted(Times loop, int counter) {}

    /** A loop with TIMES is about to look whether there is a pass left. */
    default void beforeTest(Times loop, int counter) {}

    /** A PERFORM of a paragraph, a section or a range has opened for one pass. The range starts next. */
    default void opened(OpenPerform perform) {}

    /**
     * The run is at the end of a paragraph or section. It goes back if the newest open PERFORM waits for that, and on
     * with the next step if not.
     *
     * @param position the position of this end, as in {@link OpenPerform#end}
     */
    default void atEnd(int position) {}

    /** {@code sender} is about to be stored into {@code receiver}. Called once per receiver. */
    default void beforeMove(Sender sender, DataReference receiver) {}

    /** {@code sender} has been stored into {@code receiver}. */
    default void afterMove(Sender sender, DataReference receiver) {}

    /** The number in an item or a literal is about to be read for a calculation. */
    default void beforeRead(Field field) {}

    /**
     * A literal behind an operator has been read. This comes after {@link #beforeRead}.
     *
     * @param number its value. It has more decimal places than the literal if an earlier addition gave it some
     */
    default void literalRead(NumericLiteral literal, BigDecimal number) {}

    /**
     * A small whole number is about to be added to a receiver, or subtracted from it, through GnuCOBOL's shortcut.
     * None of the other events about results is reported for that receiver.
     *
     * @param field the receiver in storage
     * @param operand the number
     */
    default void beforeShortcut(Operator operator, Receiver receiver, Field field, Field operand) {}

    /** A division has been carried out. {@code quotient} is empty if the divisor is zero. */
    default void divided(BigDecimal dividend, BigDecimal divisor, Optional<BigDecimal> quotient) {}

    /**
     * A result is about to be stored.
     *
     * @param field the receiver in storage
     * @param result empty after a division by zero. The receiver keeps its bytes then
     */
    default void beforeStore(Receiver receiver, Field field, Optional<BigDecimal> result) {}

    /** @param sizeError whether there was no result, or one with too many digits for the receiver */
    default void afterStore(Receiver receiver, Field field, boolean sizeError) {}

    /** An arithmetic statement is done with all its receivers. The phrase that applies comes next, if there is one. */
    default void calculated(ArithmeticStatement statement, boolean sizeError) {}

    /** {@code operand} is about to be displayed. {@code field} holds its bytes as they are stored. */
    default void beforeDisplay(Operand operand, Field field) {}

    /** {@code operand} has been displayed as {@code shown}. */
    default void afterDisplay(Operand operand, Field field, byte[] shown) {}
}

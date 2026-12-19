package cobolparity.engine;

import cobolparity.ir.DataItem;
import cobolparity.ir.DataReference;
import cobolparity.ir.Operand;
import cobolparity.ir.Sender;
import cobolparity.ir.Statement;
import cobolparity.runtime.Field;

/**
 * Watches a run. It sees what happens in the order it happens, and cannot change it: a {@link Field} can
 * only be read from here.
 */
public interface RunObserver {
    /** Watches nothing. */
    RunObserver NONE = new RunObserver() {};

    /**
     * An item has its start value. Called for every item, in source order, before the first statement.
     *
     * @param field the item in storage. It stays valid, and always shows what the item holds by then
     */
    default void started(DataItem item, Field field) {}

    /** {@code statement} is about to run. Called for the statements of SIZE ERROR phrases as well. */
    default void beforeStatement(Statement statement) {}

    /** {@code sender} is about to be stored into {@code receiver}. Called once per receiver. */
    default void beforeMove(Sender sender, DataReference receiver) {}

    /** {@code sender} has been stored into {@code receiver}. */
    default void afterMove(Sender sender, DataReference receiver) {}

    /** {@code operand} is about to be displayed. {@code field} holds its bytes as they are stored. */
    default void beforeDisplay(Operand operand, Field field) {}

    /** {@code operand} has been displayed as {@code shown}. */
    default void afterDisplay(Operand operand, Field field, byte[] shown) {}
}

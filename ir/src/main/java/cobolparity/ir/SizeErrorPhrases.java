package cobolparity.ir;

import java.util.List;

/**
 * The statements of {@code ON SIZE ERROR} and {@code NOT ON SIZE ERROR}. A phrase that is written has at least
 * one statement, so an empty list stands for a phrase that is not there.
 *
 * <p>Already the presence of a phrase changes the statement: a receiver then keeps its bytes when the result has
 * too many digits for it.
 */
public record SizeErrorPhrases(List<Statement> onSizeError, List<Statement> notOnSizeError) {
    /** Neither phrase. */
    public static final SizeErrorPhrases NONE = new SizeErrorPhrases(List.of(), List.of());

    public SizeErrorPhrases {
        onSizeError = List.copyOf(onSizeError);
        notOnSizeError = List.copyOf(notOnSizeError);
    }
}

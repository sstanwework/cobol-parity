package cobolparity.ir;

/**
 * {@code CONTINUE}, which does nothing. It is kept because the place where it stands can matter: with a SIZE ERROR
 * phrase, a receiver keeps its bytes when a result is too large for it, whatever the phrase does.
 */
public record Continue(int line) implements Statement {}

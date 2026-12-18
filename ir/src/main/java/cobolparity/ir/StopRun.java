package cobolparity.ir;

/**
 * {@code STOP RUN}.
 *
 * @param line the 1-based source line of the STOP verb
 */
public record StopRun(int line) implements Statement {}

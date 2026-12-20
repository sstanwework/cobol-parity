package cobolparity.engine;

import cobolparity.ir.Perform;

/**
 * A PERFORM of a paragraph, a section or a range that has not returned yet. The numbers are positions in the list of
 * steps.
 *
 * @param start where the range starts
 * @param end where it ends
 * @param back where the run goes on when it gets there
 */
public record OpenPerform(Perform statement, int start, int end, int back) {}

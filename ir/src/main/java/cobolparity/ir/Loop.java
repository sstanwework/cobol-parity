package cobolparity.ir;

/** How often the statements of a {@link Perform} or {@link InlinePerform} run. */
public sealed interface Loop permits Once, Times, Until, Varying {}

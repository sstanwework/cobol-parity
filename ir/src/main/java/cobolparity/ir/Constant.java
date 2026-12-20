package cobolparity.ir;

/**
 * A condition that is certain before the program runs: {@code ANY} in an {@code EVALUATE}, or a comparison with a
 * literal that has more digits than the item. GnuCOBOL's compiler settles the latter without a look at the item.
 */
public record Constant(boolean value) implements Condition {}

package cobolparity.oracle.generator;

import java.util.List;

/** Draws numeric literals. */
final class NumberChoices {
    static final int MAX_DIGITS = 38;

    private static final String DIGITS = "0123456789";
    private static final List<String> ZEROS = List.of("0", "0", "00", "0.0", "-0", ".00");
    /** Numbers with short and endless fractions as divisors, and steps around a limit as summands. */
    private static final List<String> SMALL = List.of(
            "1", "1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "100", "-1", "-2", "-3", "+1", ".5", "0.1", "1.5",
            "-.25", ".125", "0.99");
    /** Around the largest numbers of 32 and 64 bits, and of 9 and 18 digits. */
    private static final List<String> LIMITS = List.of(
            "-2147483648", "2147483647", "-2147483647", "2147483648", "4294967295", "4294967296", "999999999",
            "1000000000", "999999999999999999", "1000000000000000000", "9223372036854775807", "-9223372036854775808");

    /** Whole numbers of 32 bits, with the ones where something special can happen more than once. */
    private static final List<String> WHOLE = List.of(
            "0", "0", "1", "-1", "5", "100", "-999999999", "2147483647", "-2147483648", "-2147483648");

    /** Numbers that leave an endless fraction when they divide most others. */
    private static final List<String> ENDLESS = List.of("3", "3", "7", "-6", "9", "11", "0.3", "1.2", "-.7");

    private final Choices choices;

    NumberChoices(Choices choices) {
        this.choices = choices;
    }

    String digits(int count) {
        int kind = choices.below(6);
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < count; i++) {
            digits.append(switch (kind) {
                case 0 -> '0';
                case 1 -> '9';
                // Zeros on one side, where they get cut off or filled in.
                case 2 -> i < count / 2 ? '0' : choices.pick(DIGITS);
                case 3 -> i >= count / 2 ? '0' : choices.pick(DIGITS);
                default -> choices.pick(DIGITS);
            });
        }
        return digits.toString();
    }

    /** A literal with about as many digits as the picture has. */
    Term.Number near(Picture picture, boolean signAllowed, boolean decimalsAllowed) {
        int whole = choices.oneIn(20)
                ? choices.between(1, MAX_DIGITS)
                : Math.min(MAX_DIGITS, Math.max(0, picture.whole() + choices.between(-2, 2)));
        int scale = !decimalsAllowed || choices.oneIn(3) ? 0 : Math.max(0, picture.scale() + choices.between(-2, 2));
        scale = Math.min(scale, MAX_DIGITS - whole);
        if (whole + scale == 0) {
            whole = 1;
        }
        String sign = signAllowed ? choices.pick(List.of("", "", "+", "-", "-")) : "";
        return new Term.Number(sign + digits(whole) + (scale > 0 ? "." + digits(scale) : ""));
    }

    /** A literal to calculate with, when the result goes to an item with this picture. */
    Term.Number operand(Picture receiver) {
        return switch (choices.below(12)) {
            case 0 -> new Term.Number(choices.pick(ZEROS));
            case 1, 2, 3 -> new Term.Number(choices.pick(SMALL));
            case 4 -> new Term.Number(choices.pick(LIMITS));
            case 5 -> new Term.Number(sign() + fullest(receiver));
            case 6 -> new Term.Number(sign() + half(receiver));
            default -> near(receiver, true, true);
        };
    }

    /** A divisor whose quotients mostly have more decimal places than a division keeps. */
    Term.Number endless() {
        return new Term.Number(choices.pick(ENDLESS));
    }

    /** A whole number that fits into 32 bits. */
    Term.Number small() {
        return new Term.Number(choices.pick(WHOLE));
    }

    private String sign() {
        return choices.oneIn(2) ? "-" : "";
    }

    /** The largest number that fits. */
    private static String fullest(Picture picture) {
        return "9".repeat(picture.whole()) + (picture.scale() > 0 ? "." + "9".repeat(picture.scale()) : "");
    }

    /** A number that lies exactly between two that fit, if there is room for one more digit. */
    private String half(Picture picture) {
        int whole = Math.min(picture.whole(), MAX_DIGITS - picture.scale() - 1);
        return whole < 0 ? fullest(picture) : digits(whole) + "." + digits(picture.scale()) + "5";
    }
}

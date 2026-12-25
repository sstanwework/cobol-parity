package cobolparity.oracle.generator;

import java.math.BigDecimal;
import java.math.RoundingMode;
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

    /** A literal with as many digits as the picture has, split in other ways. */
    Term.Number asLongAs(Picture picture, boolean signAllowed, boolean decimalsAllowed) {
        int length = Math.min(MAX_DIGITS, picture.length());
        int scale = decimalsAllowed && !choices.oneIn(3) ? choices.between(0, length - 1) : 0;
        String sign = signAllowed ? choices.pick(List.of("", "+", "-")) : "";
        return new Term.Number(sign + digits(length - scale) + (scale > 0 ? "." + digits(scale) : ""));
    }

    /** A literal with one digit fewer than the picture has, or one more, split in any way, with any sign. */
    Term.Number besides(Picture picture, boolean decimalsAllowed) {
        int length = Math.clamp(picture.length() + (choices.oneIn(2) ? -1 : 1), 1, MAX_DIGITS);
        int scale = decimalsAllowed && !choices.oneIn(3) ? choices.between(0, length - 1) : 0;
        String sign = choices.pick(List.of("", "+", "-"));
        return new Term.Number(sign + digits(length - scale) + (scale > 0 ? "." + digits(scale) : ""));
    }

    /**
     * A literal that is close to what the item has at the start, or the same in another form. The literal need not
     * have the decimal places of the item.
     */
    Term.Number closeTo(SourceItem item) {
        Picture picture = item.picture();
        if (picture.length() >= MAX_DIGITS - 1 || choices.oneIn(6)) {
            return near(picture, true, true);
        }
        BigDecimal start = item.value().orElse(null) instanceof Term.Number number
                ? stored(new BigDecimal(number.written()), picture)
                : BigDecimal.ZERO.setScale(picture.scale());
        BigDecimal step = BigDecimal.ONE.movePointLeft(choices.oneIn(2) ? 0 : picture.scale());
        BigDecimal close = switch (choices.below(9)) {
            case 0, 1, 2 -> start;
            case 3 -> start.add(step);
            case 4 -> start.subtract(step);
            case 5 -> start.negate();
            case 6 -> start.add(new BigDecimal(choices.pick(List.of("0.5", "-0.5", "0.05"))));
            // More than the item can hold.
            case 7 -> start.add(
                    BigDecimal.TEN.pow(picture.whole()).multiply(BigDecimal.valueOf(choices.oneIn(2) ? 1 : -1)));
            default -> BigDecimal.ZERO;
        };
        String digits = close.abs().toPlainString();
        if (choices.oneIn(6)) {
            digits = "0" + digits;
        }
        if (choices.oneIn(6) && digits.contains(".")) {
            digits += "0";
        }
        if (digits.replace(".", "").length() > MAX_DIGITS) {
            return near(picture, true, true);
        }
        String sign = close.signum() < 0 ? "-" : choices.oneIn(8) ? "+" : choices.oneIn(12) ? "-" : "";
        return new Term.Number(sign + digits);
    }

    /** What is left of a number in an item with this picture. */
    private static BigDecimal stored(BigDecimal number, Picture picture) {
        BigDecimal cut = number.setScale(picture.scale(), RoundingMode.DOWN);
        BigDecimal left = cut.remainder(BigDecimal.TEN.pow(picture.whole()));
        return picture.signed() ? left : left.abs();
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

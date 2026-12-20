package cobolparity.oracle.generator;

import java.util.List;

/**
 * A picture and the way it is written.
 *
 * @param text whether this is {@code X}; otherwise it is numeric
 * @param whole the number of characters, or of digits in front of the decimal point
 * @param scale the number of digits after the decimal point
 * @param signed whether it starts with {@code S}
 * @param idlePoint whether a {@code V} is written although no digit follows it
 * @param form how repeated symbols are written
 */
public record Picture(boolean text, int whole, int scale, boolean signed, boolean idlePoint, Form form) {

    /** Ways to write a symbol that occurs several times, here three times. */
    public enum Form {
        /** {@code 9(3)}, but a single {@code 9} without a count. */
        COUNTED,
        /** {@code 9(3)}, and {@code 9(1)}. */
        ALWAYS_COUNTED,
        /** {@code 9(003)}. */
        LEADING_ZEROS,
        /** {@code 999}. */
        SPELLED,
        /** {@code 99(2)}. */
        SPLIT
    }

    /** A longer run of symbols is not spelled out. The picture has to fit on a line. */
    private static final int MAX_SPELLED = 20;

    public Picture {
        if (whole + scale < 1 || text && (scale > 0 || signed || idlePoint) || scale > 0 && idlePoint) {
            throw new IllegalArgumentException("no such picture");
        }
    }

    static Picture plainText(int length) {
        return new Picture(true, length, 0, false, false, Form.COUNTED);
    }

    static Picture plainNumber(int whole, int scale, boolean signed) {
        return new Picture(false, whole, scale, signed, false, Form.COUNTED);
    }

    /** How many bytes an item with this picture has. */
    public int length() {
        return whole + scale;
    }

    /** Whether two items hold the same kind of value, however their pictures are written. */
    boolean sameTypeAs(Picture other) {
        return text == other.text && whole == other.whole && scale == other.scale && signed == other.signed;
    }

    Picture written(Form form) {
        return new Picture(text, whole, scale, signed, idlePoint, form);
    }

    public String written() {
        if (text) {
            return symbols("X", whole);
        }
        String point = scale > 0 || idlePoint ? "V" : "";
        return (signed ? "S" : "") + symbols("9", whole) + point + symbols("9", scale);
    }

    private String symbols(String symbol, int count) {
        if (count == 0) {
            return "";
        }
        return switch (form) {
            case COUNTED -> count == 1 ? symbol : symbol + "(" + count + ")";
            case ALWAYS_COUNTED -> symbol + "(" + count + ")";
            case LEADING_ZEROS -> symbol + "(00" + count + ")";
            case SPELLED -> count <= MAX_SPELLED ? symbol.repeat(count) : symbol + "(" + count + ")";
            case SPLIT -> count == 1 ? symbol : symbol + symbol + "(" + (count - 1) + ")";
        };
    }

    static final List<Form> FORMS = List.of(Form.values());
}

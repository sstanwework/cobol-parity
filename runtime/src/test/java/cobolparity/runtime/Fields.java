package cobolparity.runtime;

import cobolparity.ir.AlphanumericLiteral;
import cobolparity.ir.AlphanumericType;
import cobolparity.ir.DataType;
import cobolparity.ir.GroupType;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.NumericType;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Builds fields for tests from short notation, and reads them back as text. */
final class Fields {
    private static final Pattern NUMERIC = Pattern.compile("(S?)(9*)V?(9*)");
    private static final Pattern LITERAL = Pattern.compile("([+-]?)([0-9]*)\\.?([0-9]*)");

    private Fields() {}

    /** The type of a picture without repetition counts, such as {@code XXX} or {@code S99V9}. A group is {@code GGG}. */
    static DataType type(String picture) {
        if (picture.matches("G+")) {
            return new GroupType(picture.length());
        }
        if (picture.matches("X+")) {
            return new AlphanumericType(picture.length());
        }
        Matcher m = NUMERIC.matcher(picture);
        if (!m.matches()) {
            throw new IllegalArgumentException(picture);
        }
        int scale = m.group(3).length();
        return new NumericType(m.group(2).length() + scale, scale, !m.group(1).isEmpty());
    }

    /** An item that holds exactly {@code bytes}. */
    static Field holding(String picture, String bytes) {
        return new Field(bytes.getBytes(StandardCharsets.ISO_8859_1), 0, type(picture));
    }

    /** An item whose old content, question marks, must be gone after a move. */
    static Field receiver(String picture) {
        return holding(picture, "?".repeat(type(picture).length()));
    }

    /** A literal as written in source: in quotation marks, or a number. */
    static Field literal(String source) {
        if (source.startsWith("\"")) {
            return Field.of(new AlphanumericLiteral(source.substring(1, source.length() - 1)));
        }
        return Field.of(number(source));
    }

    /** A numeric literal as written in source. */
    static NumericLiteral number(String source) {
        Matcher m = LITERAL.matcher(source);
        if (!m.matches()) {
            throw new IllegalArgumentException(source);
        }
        NumericLiteral.Sign sign =
                switch (m.group(1)) {
                    case "+" -> NumericLiteral.Sign.PLUS;
                    case "-" -> NumericLiteral.Sign.MINUS;
                    default -> NumericLiteral.Sign.NONE;
                };
        return new NumericLiteral(sign, m.group(2) + m.group(3), m.group(3).length());
    }

    static String stored(Field field) {
        return text(field.bytes());
    }

    static String text(byte[] bytes) {
        return new String(bytes, StandardCharsets.ISO_8859_1);
    }
}

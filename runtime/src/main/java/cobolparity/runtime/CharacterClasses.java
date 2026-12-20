package cobolparity.runtime;

import cobolparity.ir.CharacterClass;
import cobolparity.ir.NumericType;

/** Class conditions. They look at the bytes of a field, whatever its picture is, and change none of them. */
public final class CharacterClasses {
    private CharacterClasses() {}

    /**
     * Whether every character of the field is in the class. Letters are those from A to Z and from a to z, and a space
     * is in each of the three alphabetic classes. Only digits are numeric, and the last digit of a signed field may
     * carry its sign.
     */
    public static boolean contains(CharacterClass characters, Field field) {
        byte[] bytes = field.bytes();
        for (int i = 0; i < bytes.length; i++) {
            boolean signed = i == bytes.length - 1 && field.type() instanceof NumericType type && type.signed();
            boolean matches =
                    switch (characters) {
                        case NUMERIC ->
                            SignedDigits.isDigit(bytes[i]) || signed && SignedDigits.isNegativeDigit(bytes[i]);
                        case ALPHABETIC -> isLower(bytes[i]) || isUpper(bytes[i]) || bytes[i] == ' ';
                        case ALPHABETIC_LOWER -> isLower(bytes[i]) || bytes[i] == ' ';
                        case ALPHABETIC_UPPER -> isUpper(bytes[i]) || bytes[i] == ' ';
                    };
            if (!matches) {
                return false;
            }
        }
        return true;
    }

    private static boolean isLower(byte b) {
        return b >= 'a' && b <= 'z';
    }

    private static boolean isUpper(byte b) {
        return b >= 'A' && b <= 'Z';
    }
}

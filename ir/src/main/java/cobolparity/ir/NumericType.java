package cobolparity.ir;

/**
 * A numeric picture with USAGE DISPLAY, such as {@code PIC S9(3)V99}. It has one byte per digit. The
 * decimal point and the sign take no byte of their own.
 *
 * @param digits the number of digit positions, those after the decimal point included, at least one
 * @param scale how many of them stand after the decimal point
 * @param signed whether the picture has an {@code S}
 */
public record NumericType(int digits, int scale, boolean signed) implements DataType {
    public NumericType {
        if (digits < 1 || scale < 0 || scale > digits) {
            throw new IllegalArgumentException("digits " + digits + ", scale " + scale);
        }
    }

    @Override
    public int length() {
        return digits;
    }
}

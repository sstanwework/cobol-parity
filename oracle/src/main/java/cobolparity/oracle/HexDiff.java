package cobolparity.oracle;

import java.util.Arrays;
import java.util.HexFormat;

/** Shows where two byte sequences differ, as a hex dump of the rows that are not the same. */
public final class HexDiff {
    private static final int ROW = 16;
    private static final int MAX_DIFFERENT_ROWS = 8;
    private static final HexFormat HEX = HexFormat.ofDelimiter(" ");

    private HexDiff() {}

    /**
     * Describes the difference between two sequences that are not equal. Lines starting with -
     * are the reference, lines starting with + are ours.
     */
    public static String describe(byte[] reference, byte[] ours) {
        int first = Arrays.mismatch(reference, ours);
        if (first < 0) {
            throw new IllegalArgumentException("the sequences are equal");
        }
        StringBuilder text = new StringBuilder();
        text.append("first difference at byte ").append(first)
                .append(String.format(" (0x%x)", first))
                .append("; GnuCOBOL (-) wrote ").append(reference.length)
                .append(" bytes, cobol-parity (+) wrote ").append(ours.length).append(" bytes\n");
        int firstRow = first / ROW;
        if (firstRow > 0) {
            appendRow(text, ' ', reference, firstRow - 1);
        }
        int rows = (Math.max(reference.length, ours.length) + ROW - 1) / ROW;
        int different = 0;
        for (int row = firstRow; row < rows; row++) {
            if (Arrays.equals(slice(reference, row), slice(ours, row))) {
                continue;
            }
            different++;
            if (different <= MAX_DIFFERENT_ROWS) {
                appendRow(text, '-', reference, row);
                appendRow(text, '+', ours, row);
            }
        }
        if (different > MAX_DIFFERENT_ROWS) {
            text.append("  ... ").append(different - MAX_DIFFERENT_ROWS).append(" more rows differ\n");
        }
        return text.toString();
    }

    private static byte[] slice(byte[] bytes, int row) {
        int from = Math.min(row * ROW, bytes.length);
        return Arrays.copyOfRange(bytes, from, Math.min(from + ROW, bytes.length));
    }

    private static void appendRow(StringBuilder text, char side, byte[] bytes, int row) {
        byte[] slice = slice(bytes, row);
        if (slice.length == 0) {
            return;
        }
        StringBuilder printable = new StringBuilder();
        for (byte b : slice) {
            printable.append(b >= 0x20 && b < 0x7f ? (char) b : '.');
        }
        text.append(String.format("%c %08x  %-47s  |%s|%n", side, row * ROW, HEX.formatHex(slice), printable)
                .replace("\r\n", "\n"));
    }
}

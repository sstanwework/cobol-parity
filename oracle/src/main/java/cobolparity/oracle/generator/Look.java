package cobolparity.oracle.generator;

import java.util.List;
import java.util.Locale;

/**
 * How one token is laid out. The printer follows it as far as the 65 columns of program text allow.
 *
 * @param column the column to start a new line at, or 0 to stay on the line if the token fits
 * @param extraSpaces how many spaces more than necessary stand in front of it on the same line. The first
 *     word of a statement, item or header stays on the line of the one before only if this is above 0
 * @param tight whether no space stands in front of it on the same line if it is part of a formula and COBOL does not
 *     need one there
 * @param letters the case of its letters, if it is not a literal
 * @param runsOn whether a literal that does not fit starts here anyway and continues on the next line. If
 *     not, it starts on a new line first
 * @param continuationColumn where a continued literal starts on its next lines
 * @param dropsSpaces whether spaces at the end of a continued line are left out of the file
 * @param linesBefore complete comment or blank lines in front of the line that the token starts
 * @param sequence the text in columns 1-6 of the line that the token starts
 * @param beyond the text from column 73 on of the line that the token starts
 */
public record Look(
        int column,
        int extraSpaces,
        boolean tight,
        Letters letters,
        boolean runsOn,
        int continuationColumn,
        boolean dropsSpaces,
        List<String> linesBefore,
        String sequence,
        String beyond) {

    /** The case of the letters in a word. COBOL words mean the same in any case. */
    public enum Letters {
        UPPER,
        LOWER,
        /** The first letter of every part is a capital: {@code Working-Storage}. */
        CAPITALS,
        /** Capitals and small letters in turn. */
        MIXED;

        String apply(String word) {
            StringBuilder result = new StringBuilder(word.toUpperCase(Locale.ROOT));
            for (int i = 0; i < result.length(); i++) {
                boolean small = switch (this) {
                    case UPPER -> false;
                    case LOWER -> true;
                    case CAPITALS -> i > 0 && word.charAt(i - 1) != '-';
                    case MIXED -> i % 2 == 1;
                };
                if (small) {
                    result.setCharAt(i, Character.toLowerCase(result.charAt(i)));
                }
            }
            return result.toString();
        }
    }

    /** One space between tokens, capitals, and nothing that is not needed. */
    public static final Look PLAIN = new Look(0, 0, false, Letters.UPPER, false, 12, false, List.of(), "", "");

    public Look {
        linesBefore = List.copyOf(linesBefore);
    }

    boolean startsLine() {
        return column > 0 || !linesBefore.isEmpty() || !sequence.isEmpty() || !beyond.isEmpty();
    }
}

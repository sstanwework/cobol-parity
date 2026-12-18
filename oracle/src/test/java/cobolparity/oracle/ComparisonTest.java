package cobolparity.oracle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** One different byte is a difference, and the report shows it. */
class ComparisonTest {

    private static Comparison compare(String reference, int referenceExit, String ours, int oursExit) {
        return new Comparison(
                new ProgramResult(reference.getBytes(StandardCharsets.ISO_8859_1), referenceExit),
                new ProgramResult(ours.getBytes(StandardCharsets.ISO_8859_1), oursExit));
    }

    @Test
    void equalOutputAndExitCodeAreIdentical() {
        Comparison comparison = compare("A\n", 0, "A\n", 0);
        assertTrue(comparison.identical());
        assertEquals("identical: 2 bytes of standard output, exit code 0\n", comparison.report());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "'A\n' | 'A'", "'A\n' | 'A\r\n'", "'A\n' | 'A \n'", "'A\n' | 'a\n'", "'' | '\n'", "'A\n' | ' A\n'", "'\0' | ' '",
    })
    void whitespaceLineEndingsAndCaseAllCount(String reference, String ours) {
        assertFalse(compare(reference, 0, ours, 0).identical());
        assertFalse(compare(ours, 0, reference, 0).identical());
    }

    @Test
    void aDifferentExitCodeIsADifference() {
        Comparison comparison = compare("A\n", 0, "A\n", 1);
        assertFalse(comparison.identical());
        assertEquals("different\nexit code: GnuCOBOL 0, cobol-parity 1\n", comparison.report());
    }

    @Test
    void theReportShowsTheRowBeforeAndTheRowsThatDiffer() {
        assertEquals(
                """
                different
                standard output: first difference at byte 18 (0x12); GnuCOBOL (-) wrote 20 bytes, cobol-parity (+) wrote 19 bytes
                  00000000  30 31 32 33 34 35 36 37 38 39 61 62 63 64 65 66  |0123456789abcdef|
                - 00000010  67 68 20 0a                                      |gh .|
                + 00000010  67 68 0a                                         |gh.|
                """,
                compare("0123456789abcdefgh \n", 0, "0123456789abcdefgh\n", 0).report());
    }

    @Test
    void aMissingRowIsShownOnOneSideOnly() {
        assertEquals(
                """
                different
                standard output: first difference at byte 0 (0x0); GnuCOBOL (-) wrote 1 bytes, cobol-parity (+) wrote 0 bytes
                - 00000000  0a                                               |.|
                """,
                compare("\n", 0, "", 0).report());
    }

    @Test
    void aLongDifferenceIsCutShort() {
        String report = compare("A".repeat(16 * 20), 0, "B".repeat(16 * 20), 0).report();
        assertTrue(report.endsWith("  ... 12 more rows differ\n"), report);
        assertEquals(8, report.lines().filter(line -> line.startsWith("- ")).count());
    }
}

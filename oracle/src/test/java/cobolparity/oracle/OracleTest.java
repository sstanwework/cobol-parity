package cobolparity.oracle;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;

/** The installed GnuCOBOL is the pinned one, and it compiles and runs what it is given. */
@Tag("oracle")
class OracleTest {

    private static byte[] program(String... statements) {
        String source = "       IDENTIFICATION DIVISION.\n       PROGRAM-ID. ORACLE-TEST.\n       PROCEDURE DIVISION.\n"
                + String.join("\n", statements).indent(11);
        return source.getBytes(StandardCharsets.ISO_8859_1);
    }

    @Test
    void outputAndExitCodeComeBack() throws Exception {
        ProgramResult result = Oracle.open().compileAndRun(program(
                "DISPLAY \"ONE\" ' TWO'.", "DISPLAY \"OPEN\" WITH NO ADVANCING.", "STOP RUN RETURNING 7."));
        assertArrayEquals("ONE TWO\nOPEN".getBytes(StandardCharsets.ISO_8859_1), result.stdout());
        assertEquals(7, result.exitCode());
    }

    /** A program with an item X of {@code length} spaces, which DISPLAY writes with a line feed behind it. */
    private static byte[] displaying(int length, String... lines) {
        String source = "       IDENTIFICATION DIVISION.\n       PROGRAM-ID. ORACLE-TEST.\n"
                + "       DATA DIVISION.\n       WORKING-STORAGE SECTION.\n"
                + "       01 X PIC X(" + length + ") VALUE SPACES.\n"
                + "       01 Y PIC X(" + (length - 1) + ") VALUE SPACES.\n"
                + "       PROCEDURE DIVISION.\n"
                + String.join("\n", lines).indent(7);
        return source.getBytes(StandardCharsets.ISO_8859_1);
    }

    @Test
    void aRunThatWritesTooMuchIsStopped() {
        byte[] endless = displaying(1023, "P-1.", "    DISPLAY X.", "    GO TO P-1.");
        OracleException e = assertThrows(OracleException.class, () -> Oracle.open().compileAndRun(endless));
        assertEquals("./prog wrote 33554432 bytes or more, the most that one run can write", e.getMessage());
    }

    @Test
    void aRunJustBelowTheOutputLimitComesBackWhole() throws Exception {
        // 32,767 lines of 1,024 bytes, and one of 1,023.
        ProgramResult result = Oracle.open().compileAndRun(displaying(
                1023, "    PERFORM 32767 TIMES", "        DISPLAY X", "    END-PERFORM.", "    DISPLAY Y."));
        byte[] expected = (" ".repeat(1023) + "\n").repeat(32767).concat(" ".repeat(1022) + "\n")
                .getBytes(StandardCharsets.ISO_8859_1);
        assertEquals((32 << 20) - 1, expected.length);
        assertArrayEquals(expected, result.stdout());
        assertEquals(0, result.exitCode());
    }

    @Test
    void aProgramThatDoesNotCompileIsReportedWithTheCompilerMessage() {
        RejectedByOracleException e = assertThrows(
                RejectedByOracleException.class, () -> Oracle.open().compileAndRun(program("DISPLAY NO-SUCH-ITEM.")));
        assertTrue(e.getMessage().contains("'NO-SUCH-ITEM' is not defined"), e.getMessage());
    }

    @Test
    @EnabledOnOs(value = OS.WINDOWS, disabledReason = "there is no WSL to look in")
    void aMissingDistributionFails() {
        OracleException e = assertThrows(
                OracleException.class,
                () -> Oracle.open(new WslLauncher("No-Such-Distribution"), OracleVersions.locked()));
        assertTrue(e.getMessage().startsWith(
                "wsl.exe could not use the WSL distribution No-Such-Distribution"), e.getMessage());
    }
}

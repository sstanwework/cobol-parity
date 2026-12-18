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

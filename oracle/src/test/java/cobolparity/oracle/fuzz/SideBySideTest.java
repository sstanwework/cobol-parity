package cobolparity.oracle.fuzz;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cobolparity.oracle.BatchResult;
import cobolparity.oracle.Oracle;
import cobolparity.oracle.ProgramResult;
import cobolparity.oracle.fuzz.Finding.Kind;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Each kind of finding is recognised, and equal results are no finding. */
class SideBySideTest {
    private static final String USUAL_MESSAGES =
            """
            prog.cbl:6: warning: value size exceeds data size [-Wothers]
            <command-line>: warning: "_FORTIFY_SOURCE" redefined
            <command-line>: note: this is the location of the previous definition
            """;
    private static final String OVERRUN =
            "/tmp/cob394_0.c:133:3: warning: 'memset' writing 3 bytes into a region of size 2 overflows the"
                    + " destination [-Wstringop-overflow=]\n";

    private static byte[] ascii(String text) {
        return text.getBytes(StandardCharsets.US_ASCII);
    }

    private static Trial.Ours ours(String stdout, String storage) {
        return new Trial.Ours(new ProgramResult(ascii(stdout), 0), ascii(storage));
    }

    private static BatchResult gnuCobol(String stdout, int exitCode) {
        return new BatchResult(USUAL_MESSAGES, Optional.of(new ProgramResult(ascii(stdout), exitCode)));
    }

    private static void assertFinding(Kind kind, BatchResult reference, BatchResult withStorage) {
        assertEquals(kind, SideBySide.compare(ours("OUT\n", "12"), reference, withStorage).orElseThrow().kind());
    }

    @Test
    void equalResultsAreNoFinding() {
        assertEquals(
                Optional.empty(),
                SideBySide.compare(ours("OUT\n", "12"), gnuCobol("OUT\n", 0), gnuCobol("OUT\n12", 0)));
    }

    @Test
    void aDifferentExitCodeIsFound() {
        assertFinding(Kind.EXIT_CODE, gnuCobol("OUT\n", 32), gnuCobol("OUT\n12", 32));
    }

    @Test
    void differentOutputIsFound() {
        assertFinding(Kind.OUTPUT, gnuCobol("OUT \n", 0), gnuCobol("OUT \n12", 0));
    }

    @Test
    void differentStorageIsFound() {
        assertFinding(Kind.STORED_BYTES, gnuCobol("OUT\n", 0), gnuCobol("OUT\n1 ", 0));
    }

    @Test
    void buildsThatDisagreeAreFound() {
        assertFinding(Kind.GNUCOBOL_BUILDS_DIFFER, gnuCobol("OUT\n", 0), gnuCobol("OUT\n12", 32));
        assertFinding(Kind.GNUCOBOL_BUILDS_DIFFER, gnuCobol("OUT\n", 0), gnuCobol("OUX\n12", 0));
        assertFinding(Kind.GNUCOBOL_BUILDS_DIFFER, gnuCobol("OUT\n", 0), gnuCobol("OUT\n123", 0));
        assertFinding(Kind.GNUCOBOL_BUILDS_DIFFER, gnuCobol("OUT\n", 0), gnuCobol("OU", 0));
    }

    @Test
    void aProgramThatDoesNotCompileIsFound() {
        BatchResult refused = new BatchResult("prog.cbl:9: error: 'A-1' is not defined\n", Optional.empty());
        assertFinding(Kind.NOT_COMPILED_BY_GNUCOBOL, refused, refused);
        assertFinding(Kind.NOT_COMPILED_BY_GNUCOBOL, gnuCobol("OUT\n", 0), refused);
        assertEquals(
                "error: '?' is not defined",
                SideBySide.compare(ours("", ""), refused, refused).orElseThrow().signature());
    }

    @Test
    void aWarningAboutGeneratedCodeIsFoundEvenIfNothingDiffers() {
        BatchResult doubtful = new BatchResult(
                USUAL_MESSAGES + OVERRUN, Optional.of(new ProgramResult(ascii("OUT\n"), 0)));
        Finding finding = SideBySide.compare(ours("OUT\n", "12"), doubtful, gnuCobol("OUT\n12", 0)).orElseThrow();
        assertEquals(Kind.C_COMPILER_WARNING, finding.kind());
        assertTrue(finding.kind().dependsOnMemory());
        assertEquals(
                "warning: '?' writing # bytes into a region of size # overflows the destination"
                        + " [-Wstringop-overflow=]",
                finding.signature());
    }

    @Test
    void theUsualMessagesAreNotAFinding() {
        assertEquals(List.of(), SideBySide.cCompilerWarnings(USUAL_MESSAGES));
    }

    /** The program that showed why such warnings matter. */
    @Tag("oracle")
    @Test
    void aRealOverrunCausesTheWarning() throws IOException {
        Path overrun = Path.of(System.getProperty("cobolparity.corpus"), "m1", "rejected", "value-overrun.cbl");
        BatchResult result = Oracle.open().compileAndRunAll(List.of(Files.readAllBytes(overrun))).getFirst();
        assertFalse(SideBySide.cCompilerWarnings(result.compilerMessages()).isEmpty(), result.compilerMessages());
    }
}

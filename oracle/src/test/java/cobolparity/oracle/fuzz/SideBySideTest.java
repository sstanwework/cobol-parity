package cobolparity.oracle.fuzz;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cobolparity.oracle.BatchResult;
import cobolparity.oracle.Oracle;
import cobolparity.oracle.ProgramResult;
import cobolparity.oracle.fuzz.Finding.Kind;
import cobolparity.oracle.generator.SourceProgram;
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
        assertEquals(List.of(), new BatchResult(USUAL_MESSAGES, Optional.empty()).cCompilerWarnings());
    }

    @Test
    void aProgramThatOnlyWeFinishIsFound() {
        BatchResult stopped = new BatchResult(USUAL_MESSAGES, Optional.empty(), true);
        assertFinding(Kind.NOT_ENDED_BY_GNUCOBOL, stopped, stopped);
        assertFinding(Kind.NOT_ENDED_BY_GNUCOBOL, gnuCobol("OUT\n", 0), stopped);
        assertFinding(Kind.NOT_ENDED_BY_GNUCOBOL, stopped, gnuCobol("OUT\n12", 0));
    }

    private static byte[] endless(String statement) {
        return ascii("""
                       IDENTIFICATION DIVISION.
                       PROGRAM-ID. ENDLESS.
                       PROCEDURE DIVISION.
                       P-1.
                           %s.
                           PERFORM P-1.
                """.formatted(statement));
    }

    private static Finding finding(byte[] source) {
        SideBySide.OurRun run = SideBySide.runOurs(source);
        assertEquals(Optional.empty(), run.ended());
        assertTrue(run.isStopped());
        return run.finding().orElseThrow();
    }

    @Test
    void aProgramThatWeStopIsFound() {
        Finding steps = finding(endless("GO TO P-1"));
        assertEquals(
                new Finding(
                        Kind.STOPPED_ON_OUR_SIDE,
                        "stopped at line # after # steps, because the program may never end",
                        "stopped at line 5 after 1000000 steps, because the program may never end\n"),
                steps);
        Finding performs = finding(endless("CONTINUE"));
        assertEquals(Kind.STOPPED_ON_OUR_SIDE, performs.kind());
        assertFalse(performs.sameFailureAs(steps));
        String fiftyBytes = "\n           \"" + "A".repeat(50) + "\"";
        Finding output = finding(endless(
                "PERFORM 250000 TIMES DISPLAY" + fiftyBytes + fiftyBytes + "\n           END-PERFORM"));
        assertEquals(
                new Finding(
                        Kind.STOPPED_ON_OUR_SIDE, "stopped at # bytes of output, the most that one run can write",
                        "stopped at 33554432 bytes of output, the most that one run can write\n"),
                output);
    }

    /**
     * GnuCOBOL would run it for as long as it can. A stop at either limit is a finding, which makes its seed fail in
     * fuzz, replay and shrink.
     */
    @Tag("oracle")
    @Test
    void aProgramThatWeStopIsNotGivenToGnuCobol() {
        SourceProgram endless = SourceProgram.read(endless("GO TO P-1")).orElseThrow();
        SourceProgram deep = SourceProgram.read(endless("CONTINUE")).orElseThrow();
        SourceProgram other = SourceProgram.read(endless("STOP RUN")).orElseThrow();
        List<Trial> trials = new SideBySide(Oracle.open()).run(List.of(endless, deep, other));
        assertEquals(
                "stopped at line # after # steps, because the program may never end",
                trials.get(0).finding().orElseThrow().signature());
        assertEquals(
                "stopped at line #, because # PERFORMs are open, the most that GnuCOBOL can hold",
                trials.get(1).finding().orElseThrow().signature());
        for (Trial stopped : trials.subList(0, 2)) {
            assertEquals(Kind.STOPPED_ON_OUR_SIDE, stopped.finding().orElseThrow().kind());
            assertEquals(Optional.empty(), stopped.ours());
            assertEquals(new BatchResult("not given to GnuCOBOL\n", Optional.empty()), stopped.reference());
        }
        assertEquals(Optional.empty(), trials.get(2).finding());
        assertTrue(trials.get(2).reference().run().isPresent());
    }

    /** The program that showed why such warnings matter. */
    @Tag("oracle")
    @Test
    void aRealOverrunCausesTheWarning() throws IOException {
        Path overrun = Path.of(System.getProperty("cobolparity.corpus"), "m1", "rejected", "value-overrun.cbl");
        BatchResult result = Oracle.open().compileAndRunAll(List.of(Files.readAllBytes(overrun))).getFirst();
        assertFalse(result.cCompilerWarnings().isEmpty(), result.compilerMessages());
    }
}

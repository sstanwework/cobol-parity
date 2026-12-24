package cobolparity.oracle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

import cobolparity.engine.Interpreter;
import cobolparity.engine.RunStoppedException;
import cobolparity.frontend.Frontend;
import cobolparity.ir.Program;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

/**
 * Each program under corpus/&lt;milestone&gt;/stopped is inside the subset, but what GnuCOBOL does with it depends on
 * memory that GnuCOBOL does not own. cobol-parity stops the run with the diagnostic listed here. A stopped run is never
 * compared, so it can only count as a failure: {@code run} and {@code diff} return 2, and {@link DifferentialTest}
 * would fail such a program. docs/adr/0007-control-flow.md gives the reasons for the limits of a run, and
 * docs/adr/0008-records-and-tables.md those for references.
 */
class StoppedCorpusTest {
    private static final Path CORPUS = Path.of(System.getProperty("cobolparity.corpus"));

    private static final Map<String, String> EXPECTED = Map.of(
            "m5/stopped/perform-255-open.cbl",
            "stopped at line 18, because 254 PERFORMs are open, the most that GnuCOBOL can hold",
            "m6/stopped/literal-into-long-part.cbl",
            "stopped at line 17, because X OF G(1:L) is 5 bytes long, more than its item of 4, and GnuCOBOL takes the"
                    + " bytes of a literal beyond that from memory it does not own",
            "m6/stopped/move-overlap-number.cbl",
            "stopped at line 16, because N and X(I:4) share bytes, and GnuCOBOL's result depends on the order in which"
                    + " it moves a number",
            "m6/stopped/negative-length.cbl",
            "stopped at line 12, because X(1:L) has the length -1, and GnuCOBOL reads memory it does not own with that",
            "m6/stopped/part-past-record.cbl",
            "stopped at line 12, because X(I:2) takes bytes 6 to 7 of a record of 6, and GnuCOBOL's result depends on"
                    + " memory it does not own",
            "m6/stopped/subscript-before-record.cbl",
            "stopped at line 12, because T OF G(I) takes bytes -1 to 0 of a record of 6, and GnuCOBOL's result depends"
                    + " on memory it does not own",
            "m6/stopped/subscript-past-32-bits.cbl",
            "stopped at line 12, because T OF G(W) lies further from its record than GnuCOBOL can count in 32 bits",
            "m6/stopped/subscript-past-record.cbl",
            "stopped at line 13, because T OF G(I) takes bytes 7 to 8 of a record of 6, and GnuCOBOL's result depends"
                    + " on memory it does not own");

    /** The .cbl files directly under corpus/&lt;milestone&gt;/stopped for every milestone, sorted. */
    private static List<Path> stoppedPrograms() throws IOException {
        try (Stream<Path> files = Files.find(CORPUS, 3, (file, attributes) -> attributes.isRegularFile())) {
            return files.filter(file -> name(file).matches("[^/]+/stopped/[^/]+\\.cbl")).sorted().toList();
        }
    }

    /** A program's path below corpus/, such as {@code m5/stopped/perform-255-open.cbl}. */
    private static String name(Path file) {
        return CORPUS.relativize(file).toString().replace('\\', '/');
    }

    @Test
    void everyStoppedProgramHasAnExpectation() throws IOException {
        Set<String> found = stoppedPrograms().stream().map(StoppedCorpusTest::name).collect(Collectors.toSet());
        assertEquals(EXPECTED.keySet(), found);
    }

    @TestFactory
    List<DynamicTest> theRunOfEachStoppedProgramIsStopped() throws IOException {
        return stoppedPrograms().stream()
                .map(file -> dynamicTest(name(file), () -> requireStopped(file)))
                .toList();
    }

    private static void requireStopped(Path file) throws IOException {
        Program program = Frontend.compile(Files.readAllBytes(file));
        RunStoppedException e = assertThrows(
                RunStoppedException.class,
                () -> Interpreter.run(program, new ByteArrayOutputStream(), Interpreter.DEFAULT_MAX_STEPS));
        assertEquals(EXPECTED.get(name(file)), e.getMessage());
    }
}

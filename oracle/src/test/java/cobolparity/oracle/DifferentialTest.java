package cobolparity.oracle;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

import cobolparity.engine.Interpreter;
import cobolparity.oracle.fuzz.ReplayCommands;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

/**
 * Every program under corpus/&lt;milestone&gt;/accepted produces the same standard output and exit code on
 * GnuCOBOL and on cobol-parity, byte for byte.
 */
@Tag("oracle")
class DifferentialTest {
    private static final Path CORPUS = Path.of(System.getProperty("cobolparity.corpus"));

    @TestFactory
    List<DynamicTest> acceptedCorpusMatchesGnuCobol() throws IOException {
        List<Path> programs = acceptedPrograms();
        if (programs.isEmpty()) {
            fail("no accepted programs in " + CORPUS);
        }
        Oracle oracle = Oracle.open();
        return programs.stream()
                .map(file -> dynamicTest(name(file), () -> requireIdentical(oracle, file)))
                .toList();
    }

    /** The .cbl files directly under corpus/&lt;milestone&gt;/accepted for every milestone, sorted. */
    private static List<Path> acceptedPrograms() throws IOException {
        try (Stream<Path> files = Files.find(CORPUS, 3, (file, attributes) -> attributes.isRegularFile())) {
            return files.filter(file -> name(file).matches("[^/]+/accepted/[^/]+\\.cbl")).sorted().toList();
        }
    }

    /** A program's path below corpus/, such as {@code m0/accepted/hello.cbl}. */
    private static String name(Path file) {
        return CORPUS.relativize(file).toString().replace('\\', '/');
    }

    private static void requireIdentical(Oracle oracle, Path file) throws IOException {
        requireIdentical(oracle, name(file), Files.readAllBytes(file), Interpreter.DEFAULT_MAX_STEPS);
    }

    /** Fails unless both sides finish the program with the same output and exit code. */
    private static void requireIdentical(Oracle oracle, String name, byte[] source, long maxSteps) {
        try {
            Comparison comparison = Comparison.of(oracle, source, maxSteps);
            if (!comparison.identical()) {
                fail(name + ": " + comparison.report() + replay(name));
            }
        } catch (RejectedByOracleException | RuntimeException e) {
            fail(name + ": " + e.getMessage() + "\n" + replay(name), e);
        }
    }

    /** A run that our side stops is a failure, never a pass, whatever GnuCOBOL would do with it. */
    @Test
    void aRunStoppedAtThePerformLimitFails() throws IOException {
        String name = "m5/stopped/perform-255-open.cbl";
        byte[] source = Files.readAllBytes(CORPUS.resolve(name));
        AssertionError failure = assertThrows(
                AssertionError.class,
                () -> requireIdentical(Oracle.open(), name, source, Interpreter.DEFAULT_MAX_STEPS));
        assertTrue(
                failure.getMessage().startsWith(name + ": stopped at line 18, because 254 PERFORMs are open"),
                failure.getMessage());
    }

    @Test
    void aRunStoppedAtTheStepLimitFails() {
        byte[] source = """
                       IDENTIFICATION DIVISION.
                       PROGRAM-ID. ENDLESS.
                       PROCEDURE DIVISION.
                       P-1.
                           GO TO P-1.
                """.getBytes(StandardCharsets.US_ASCII);
        AssertionError failure = assertThrows(
                AssertionError.class, () -> requireIdentical(Oracle.open(), "endless.cbl", source, 1000));
        assertTrue(
                failure.getMessage().startsWith(
                        "endless.cbl: stopped at line 5 after 1000 steps, because the program may never end"),
                failure.getMessage());
    }

    /** The command that repeats this comparison. */
    private static String replay(String name) {
        return "Replay: " + ReplayCommands.commandLine("diff corpus/" + name);
    }
}

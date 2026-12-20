package cobolparity.oracle;

import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

import cobolparity.engine.Interpreter;
import cobolparity.oracle.fuzz.ReplayCommands;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Tag;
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
        String name = name(file);
        try {
            byte[] source = Files.readAllBytes(file);
            Comparison comparison = Comparison.of(oracle, source, Interpreter.DEFAULT_MAX_STEPS);
            if (!comparison.identical()) {
                fail(name + ": " + comparison.report() + replay(name));
            }
        } catch (RejectedByOracleException | RuntimeException e) {
            fail(name + ": " + e.getMessage() + "\n" + replay(name), e);
        }
    }

    /** The command that repeats this comparison. */
    private static String replay(String name) {
        return "Replay: " + ReplayCommands.commandLine("diff corpus/" + name);
    }
}

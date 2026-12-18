package cobolparity.oracle;

import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.TestFactory;

/**
 * Every program under corpus/m0/accepted produces the same standard output and exit code on
 * GnuCOBOL and on cobol-parity, byte for byte.
 */
@Tag("oracle")
class DifferentialTest {
    private static final String ACCEPTED = "m0/accepted";
    private static final Path CORPUS = Path.of(System.getProperty("cobolparity.corpus"));

    @TestFactory
    List<DynamicTest> acceptedCorpusMatchesGnuCobol() throws IOException {
        List<Path> programs;
        try (Stream<Path> files = Files.list(CORPUS.resolve(ACCEPTED))) {
            programs = files.filter(file -> file.toString().endsWith(".cbl")).sorted().toList();
        }
        if (programs.isEmpty()) {
            fail("no programs in corpus/" + ACCEPTED);
        }
        Oracle oracle = Oracle.open();
        return programs.stream()
                .map(file -> dynamicTest(file.getFileName().toString(), () -> requireIdentical(oracle, file)))
                .toList();
    }

    private static void requireIdentical(Oracle oracle, Path file) throws IOException {
        String name = file.getFileName().toString();
        try {
            Comparison comparison = Comparison.of(oracle, Files.readAllBytes(file));
            if (!comparison.identical()) {
                fail(name + ": " + comparison.report() + replay(name));
            }
        } catch (RejectedByOracleException | RuntimeException e) {
            fail(name + ": " + e.getMessage() + "\n" + replay(name), e);
        }
    }

    /** The command that repeats this comparison, run from the repository root. */
    private static String replay(String name) {
        String gradlew = System.getProperty("os.name").startsWith("Windows") ? ".\\gradlew" : "./gradlew";
        return "Replay: " + gradlew + " :cli:run --args=\"diff corpus/" + ACCEPTED + "/" + name + "\"";
    }
}

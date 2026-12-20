package cobolparity.oracle.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

import cobolparity.frontend.Frontend;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

/** A program that is read and written again means the same. */
class SourceReaderTest {
    private static final Path CORPUS = Path.of(System.getProperty("cobolparity.corpus"));

    /** The compiled program without the line numbers and the spelling of its name, which do not survive. */
    private static String meaning(byte[] source) {
        return Frontend.compile(source).toString()
                .replaceAll("line=\\d+", "line").replaceFirst("programId=[^,]*", "programId");
    }

    private static byte[] writtenAgain(byte[] source) {
        return SourceProgram.read(source).orElseThrow().source();
    }

    @TestFactory
    List<DynamicTest> everyCorpusProgramIsRead() throws IOException {
        try (Stream<Path> files = Files.walk(CORPUS)) {
            List<DynamicTest> tests = files.filter(file -> file.getParent().endsWith("accepted"))
                    .sorted()
                    .map(file -> dynamicTest(file.getFileName().toString(), () -> {
                        byte[] source = Files.readAllBytes(file);
                        assertEquals(meaning(source), meaning(writtenAgain(source)));
                    }))
                    .toList();
            assertFalse(tests.isEmpty());
            return tests;
        }
    }

    @Test
    void everyGeneratedProgramIsRead() {
        for (int seed = 1; seed <= 500; seed++) {
            byte[] source = ProgramGenerator.generate(seed, 60).source();
            assertEquals(meaning(source), meaning(writtenAgain(source)), "seed " + seed);
        }
    }
}

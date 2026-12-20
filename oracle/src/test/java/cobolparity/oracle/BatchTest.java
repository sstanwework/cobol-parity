package cobolparity.oracle;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** A batch gives the results that building the programs one by one gives. */
class BatchTest {
    private static final Path CORPUS = Path.of(System.getProperty("cobolparity.corpus"));

    private static byte[] ascii(String text) {
        return text.getBytes(StandardCharsets.US_ASCII);
    }

    private static byte[] program(String... statements) {
        return ascii("       IDENTIFICATION DIVISION.\n       PROGRAM-ID. BATCH-TEST.\n       PROCEDURE DIVISION.\n"
                + String.join("\n", statements).indent(11));
    }

    private static List<BatchResult> results(String answers, int count) {
        return Batch.results(ascii(answers), count);
    }

    @Tag("oracle")
    @Test
    void everyAcceptedProgramGivesTheSameResultInABatch() throws Exception {
        List<Path> files;
        try (Stream<Path> found = Files.walk(CORPUS)) {
            files = found.filter(file -> file.getParent().endsWith("accepted")).sorted().toList();
        }
        assertTrue(files.size() > 70, files.size() + " programs");
        List<byte[]> sources = new ArrayList<>();
        for (Path file : files) {
            sources.add(Files.readAllBytes(file));
        }
        Oracle oracle = Oracle.open();
        List<BatchResult> batch = oracle.compileAndRunAll(sources);
        assertEquals(files.size(), batch.size());
        IntStream.range(0, files.size()).parallel().forEach(i -> {
            try {
                ProgramResult alone = oracle.compileAndRun(sources.get(i));
                ProgramResult inBatch = batch.get(i).run().orElseThrow();
                assertArrayEquals(alone.stdout(), inBatch.stdout(), files.get(i)::toString);
                assertEquals(alone.exitCode(), inBatch.exitCode(), files.get(i)::toString);
            } catch (RejectedByOracleException e) {
                throw new AssertionError(files.get(i).toString(), e);
            }
        });
    }

    @Tag("oracle")
    @Test
    void everyPrintableCharacterSurvivesTheScript() {
        // In two halves, because the quotation mark ends the literal of the other half.
        String all = IntStream.rangeClosed(' ', '~').mapToObj(Character::toString).collect(Collectors.joining());
        String withoutQuote = all.replace("\"", "");
        byte[] source = program(
                "DISPLAY \"" + withoutQuote.substring(0, 47) + "\"",
                "\"" + withoutQuote.substring(47) + "\" '\"'.");
        ProgramResult result = Oracle.open().compileAndRunAll(List.of(source)).getFirst().run().orElseThrow();
        assertEquals(withoutQuote + "\"\n", new String(result.stdout(), StandardCharsets.US_ASCII));
    }

    @Tag("oracle")
    @Test
    void failuresStayWithTheirProgram() {
        List<BatchResult> results = Oracle.open().compileAndRunAll(List.of(
                program("DISPLAY \"ONE\".", "STOP RUN RETURNING 7."),
                program("DISPLAY NO-SUCH-ITEM."),
                program("DISPLAY \"THREE\" WITH NO ADVANCING.")));
        assertEquals(7, results.get(0).run().orElseThrow().exitCode());
        assertEquals(Optional.empty(), results.get(1).run());
        assertTrue(results.get(1).compilerMessages().contains("'NO-SUCH-ITEM' is not defined"));
        assertArrayEquals(ascii("THREE"), results.get(2).run().orElseThrow().stdout());
    }

    @Test
    void answersAreTakenApartByLength() {
        List<BatchResult> results = results("0 3 2 6\nm\n1 2 3\n" + "1 0 5 0\nerror", 2);
        assertEquals("m\n", results.get(0).compilerMessages());
        assertArrayEquals(ascii("1 2 3\n"), results.get(0).run().orElseThrow().stdout());
        assertEquals(3, results.get(0).run().orElseThrow().exitCode());
        assertEquals(new BatchResult("error", Optional.empty()), results.get(1));
    }

    @Test
    void anIncompleteAnswerFails() {
        for (String answers : List.of("", "0 0 0", "0 0 0 5\nabc", "0 0 0 1\nab", "sh: not found\n")) {
            assertThrows(OracleException.class, () -> results(answers, 1), answers);
        }
    }

    /** It has no result, so that it cannot pass for one that agrees. The others in the batch have theirs. */
    @Test
    void aProgramThatDoesNotFinishFails() {
        List<BatchResult> results = results("0 124 2 0\nm\n" + "0 0 0 3\nEND", 2);
        assertEquals(new BatchResult("m\n", Optional.empty(), true), results.get(0));
        assertFalse(results.get(1).stopped());
        assertArrayEquals(ascii("END"), results.get(1).run().orElseThrow().stdout());
        // cobc itself has to finish.
        assertThrows(OracleException.class, () -> results("124 0 0 0\n", 1));
    }

    @Tag("oracle")
    @Test
    void programsThatNeverEndAreStopped() {
        List<BatchResult> results = Oracle.open().compileAndRunAll(
                List.of(
                        program("GO TO P-1.", "P-1.", "GO TO P-1."),
                        program("DISPLAY \"LOUD\".", "P-1.", "DISPLAY \"LOUD\".", "GO TO P-1."),
                        program("DISPLAY \"END\".")),
                "3");
        assertEquals(List.of(true, true, false), results.stream().map(BatchResult::stopped).toList());
        assertEquals(Optional.empty(), results.get(0).run());
        assertEquals(Optional.empty(), results.get(1).run());
        assertArrayEquals(ascii("END\n"), results.get(2).run().orElseThrow().stdout());
    }

    @Test
    void sourcesTheScriptCannotCarryAreRefused() {
        for (String source : List.of("", "no line feed", "tab\t\n", "caf\u00e9\n", "a\n@@END-OF-PROGRAM@@\nb\n")) {
            assertThrows(
                    IllegalArgumentException.class,
                    () -> Batch.script(List.of(source.getBytes(StandardCharsets.ISO_8859_1)), "", ""),
                    source);
        }
    }
}

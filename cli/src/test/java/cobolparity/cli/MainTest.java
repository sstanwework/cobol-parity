package cobolparity.cli;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cobolparity.oracle.generator.ProgramGenerator;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class MainTest {
    private static final Path CORPUS = Path.of(System.getProperty("cobolparity.corpus"));

    private final ByteArrayOutputStream stdout = new ByteArrayOutputStream();
    private final ByteArrayOutputStream stderr = new ByteArrayOutputStream();

    private int execute(String... args) {
        return Main.execute(args, stdout, new PrintStream(stderr, true, StandardCharsets.UTF_8));
    }

    private static String corpus(String program) {
        return CORPUS.resolve(program).toString();
    }

    private String errors() {
        return stderr.toString(StandardCharsets.UTF_8);
    }

    @Test
    void runWritesTheProgramsBytes() {
        assertEquals(0, execute("run", corpus("m0/accepted/hello.cbl")), errors());
        assertArrayEquals("HELLO, WORLD\n".getBytes(StandardCharsets.US_ASCII), stdout.toByteArray());
        assertEquals("", errors());
    }

    @Test
    void anUnsupportedProgramIsNamedWithItsLine() {
        requireNamedWithItsLine("run");
    }

    /** diff opens GnuCOBOL, and checks its version, before it reads the program. */
    @Test
    @Tag("oracle")
    void diffNamesAnUnsupportedProgramWithItsLine() {
        requireNamedWithItsLine("diff");
    }

    private void requireNamedWithItsLine(String command) {
        String file = corpus("m0/rejected/display-upon.cbl");
        assertEquals(2, execute(command, file));
        assertEquals(file + ": line 6: unsupported: DISPLAY UPON" + System.lineSeparator(), errors());
        assertEquals(0, stdout.size());
    }

    private static Path threeSteps(Path directory) throws IOException {
        return Files.writeString(directory.resolve("three.cbl"), """
                       IDENTIFICATION DIVISION.
                       PROGRAM-ID. THREE.
                       PROCEDURE DIVISION.
                           DISPLAY "1".
                           DISPLAY "2".
                           DISPLAY "3".
                """);
    }

    private static String stopped(Path file) {
        return file + ": stopped at line 5 after 2 steps, because the program may never end" + System.lineSeparator();
    }

    @Test
    void aRunThatTakesTooManyStepsIsStopped(@TempDir Path directory) throws IOException {
        Path file = threeSteps(directory);
        assertEquals(2, execute("run", file.toString(), "--max-steps", "2"));
        assertEquals(stopped(file), errors());
        assertEquals("1\n2\n", output());
    }

    @Test
    @Tag("oracle")
    void aRunThatWasStoppedIsNotCompared(@TempDir Path directory) throws IOException {
        Path file = threeSteps(directory);
        assertEquals(2, execute("diff", file.toString(), "--max-steps", "2"));
        assertEquals(stopped(file), errors());
        assertEquals("", output());
    }

    private static final String PERFORM_255 = corpus("m5/stopped/perform-255-open.cbl");

    private static String stoppedAtThePerformLimit() {
        return PERFORM_255 + ": stopped at line 18, because 254 PERFORMs are open, the most that GnuCOBOL can hold"
                + System.lineSeparator();
    }

    @Test
    void aRunWithTooManyOpenPerformsIsStopped() {
        assertEquals(2, execute("run", PERFORM_255));
        assertEquals(stoppedAtThePerformLimit(), errors());
        assertEquals("", output());
    }

    @Test
    @Tag("oracle")
    void aRunStoppedAtThePerformLimitIsNotCompared() {
        assertEquals(2, execute("diff", PERFORM_255));
        assertEquals(stoppedAtThePerformLimit(), errors());
        assertEquals("", output());
    }

    /** 400,000 lines of 101 bytes are more than GnuCOBOL's side would keep, and our side stops as early. */
    @Test
    @Tag("oracle")
    void diffStopsOurSideAtTheOutputLimit(@TempDir Path directory) throws IOException {
        String fifty = "\n               \"" + "A".repeat(50) + "\"";
        Path file = Files.writeString(directory.resolve("much.cbl"), """
                       IDENTIFICATION DIVISION.
                       PROGRAM-ID. MUCH.
                       PROCEDURE DIVISION.
                           PERFORM 400000 TIMES
                               DISPLAY%s%s
                           END-PERFORM.
                """.formatted(fifty, fifty));
        assertEquals(2, execute("diff", file.toString()));
        assertEquals(
                file + ": stopped at 33554432 bytes of output, the most that one run can write"
                        + System.lineSeparator(),
                errors());
        assertEquals("", output());
    }

    @Test
    void aRunCanTakeAsManyStepsAsTheLimitSays() {
        assertEquals(0, execute("run", corpus("m0/accepted/hello.cbl"), "--max-steps", "2"), errors());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "many", "1000000000000000000"})
    void aLimitHasToBeANumber(String limit) {
        assertEquals(2, execute("run", "a.cbl", "--max-steps", limit));
        assertEquals(
                "--max-steps needs a whole number of at least 1, not " + limit + System.lineSeparator(), errors());
    }

    @Test
    void aMissingFileIsAnError() {
        assertEquals(2, execute("run", "no-such-file.cbl"));
        assertTrue(errors().startsWith("cannot read no-such-file.cbl: "), errors());
    }

    @Test
    void anythingElsePrintsTheUsage() {
        assertEquals(2, execute());
        assertEquals(2, execute("run"));
        assertEquals(2, execute("run", "a.cbl", "b.cbl"));
        assertEquals(2, execute("compile", "a.cbl"));
        assertEquals(2, execute("run", "a.cbl", "--max-steps"));
        assertEquals(2, execute("run", "a.cbl", "--size", "5"));
        assertEquals(6, errors().lines().filter(line -> line.startsWith("usage: ")).count());
        assertEquals(0, stdout.size());
    }

    @Test
    @Tag("oracle")
    void diffReportsAnIdenticalProgram() {
        assertEquals(0, execute("diff", corpus("m0/accepted/hello.cbl")), errors());
        assertEquals("identical: 13 bytes of standard output, exit code 0\n", stdout.toString(StandardCharsets.UTF_8));
    }

    @Test
    void sourceIsReadAsBytes(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("crlf.cbl");
        Files.write(file, "       IDENTIFICATION DIVISION.\r\n".getBytes(StandardCharsets.US_ASCII));
        assertEquals(2, execute("run", file.toString()));
        assertTrue(errors().contains("line 1: unsupported: carriage return (CRLF line ending)"), errors());
    }

    private String output() {
        return stdout.toString(StandardCharsets.UTF_8);
    }

    @ParameterizedTest
    @CsvSource({
        "fuzz --count 5, fuzz needs --start-seed",
        "replay, replay needs --seed",
        "replay --seed, --seed needs a number",
        "replay --seed five, '--seed needs a number, not five'",
        "replay --seed 1 --seed 2, --seed is there twice",
        "shrink --seed 1 --count 2, shrink has no option --count",
        "coverage --start-seed 1 --count 0, --count has to be from 1 to 2147483647",
        "shrink --seed 1 --size 0, --size has to be from 1 to 2147483647",
        "replay --seed 1 --profile, --profile needs rules or realistic",
        "fuzz --profile long --start-seed 1 --count 1, '--profile needs rules or realistic, not long'"
    })
    void wrongOptionsAreExplained(String command, String message) {
        assertEquals(2, execute(command.split(" ")));
        assertTrue(errors().startsWith(message + System.lineSeparator() + "usage: "), errors());
        assertEquals(0, stdout.size());
    }

    @Test
    void coverageCountsTheProgramsForEachRule() {
        assertEquals(0, execute("coverage", "--start-seed", "1", "--count", "2", "--size", "1"), errors());
        String title = "seeds 1 to 2, size 1, generator version " + ProgramGenerator.VERSION + "\nprograms  rule\n";
        assertTrue(output().startsWith(title), output());
        assertTrue(output().contains("\n2 programs, "), output());
        // Programs this small cannot exercise every rule, and the report says which are left.
        assertTrue(output().contains("\nnot exercised: "), output());
    }

    @Test
    void theProfileDecidesTheUsualSize() {
        String[] command = {"coverage", "--start-seed", "1", "--count", "1", "--profile", "realistic"};
        assertEquals(0, execute(command), errors());
        assertTrue(output().startsWith("seeds 1 to 1, profile realistic, size 300, generator version "), output());
    }

    @Test
    @Tag("oracle")
    void fuzzComparesARangeOfSeeds() {
        assertEquals(0, execute("fuzz", "--start-seed", "400", "--count", "3"), errors());
        String expected = "seeds 400 to 402, size 60, generator version " + ProgramGenerator.VERSION
                + "\n3 of 3 programs, 0 findings\nidentical: both sides agree on every program\n";
        assertTrue(output().startsWith(expected), output());
        assertTrue(output().substring(expected.length()).matches("[0-9]+ programs per minute\n"), output());
    }

    @Test
    @Tag("oracle")
    void aSeedWithoutAFindingIsReplayed() {
        assertEquals(0, execute("replay", "--seed", "400"), errors());
        assertEquals(0, execute("shrink", "--seed", "400", "--size", "5"), errors());
        assertEquals(
                "seed 400: both sides agree\nseed 400: both sides agree, there is nothing to shrink\n", output());
    }
}

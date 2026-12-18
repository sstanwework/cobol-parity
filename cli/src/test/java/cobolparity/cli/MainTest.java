package cobolparity.cli;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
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

    @ParameterizedTest
    @ValueSource(strings = {"run", "diff"})
    void anUnsupportedProgramIsNamedWithItsLine(String command) {
        String file = corpus("m0/rejected/data-division.cbl");
        assertEquals(2, execute(command, file));
        assertEquals(file + ": line 4: unsupported: DATA DIVISION" + System.lineSeparator(), errors());
        assertEquals(0, stdout.size());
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
        assertEquals(4, errors().lines().filter(line -> line.startsWith("usage: ")).count());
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
}

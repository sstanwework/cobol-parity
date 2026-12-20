package cobolparity.oracle.fuzz;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cobolparity.oracle.BatchResult;
import cobolparity.oracle.ProgramResult;
import cobolparity.oracle.generator.Profile;
import cobolparity.oracle.generator.ProgramGenerator;
import cobolparity.oracle.generator.Recipe;
import cobolparity.oracle.generator.SourceProgram;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FailureFolderTest {
    private static final Recipe RECIPE = new Recipe(Profile.RULES, 20);
    private static final SourceProgram PROGRAM = ProgramGenerator.generate(5, RECIPE);

    private static byte[] ascii(String text) {
        return text.getBytes(StandardCharsets.US_ASCII);
    }

    private static BatchResult gnuCobol(String stdout) {
        return new BatchResult("messages\n", Optional.of(new ProgramResult(ascii(stdout), 0)));
    }

    private static Path write(Path root) {
        Trial.Ours ours = new Trial.Ours(new ProgramResult(ascii("OURS\n"), 0), ascii("34"));
        BatchResult reference = gnuCobol("GNU\n");
        BatchResult withStorage = gnuCobol("GNU\n12");
        Optional<Finding> finding = SideBySide.compare(ours, reference, withStorage);
        Trial trial = new Trial(PROGRAM, Optional.of(ours), reference, withStorage, finding);
        return new FailureFolder(root).write(5, RECIPE, trial, finding.orElseThrow());
    }

    @Test
    void theFolderHoldsBothSides(@TempDir Path root) throws IOException {
        Path folder = write(root);
        assertEquals(root.resolve("seed-5"), folder);
        assertArrayEquals(PROGRAM.source(), Files.readAllBytes(folder.resolve("program.cbl")));
        assertEquals("GNU\n", Files.readString(folder.resolve("gnucobol.stdout")));
        assertEquals("OURS\n", Files.readString(folder.resolve("cobol-parity.stdout")));
        assertEquals("12", Files.readString(folder.resolve("gnucobol.storage")));
        assertEquals("34", Files.readString(folder.resolve("cobol-parity.storage")));
        assertEquals("messages\n", Files.readString(folder.resolve("gnucobol.messages")));
    }

    @Test
    void theReportSaysHowToRepeatIt(@TempDir Path root) throws IOException {
        String report = Files.readString(write(root).resolve("report.txt"));
        assertTrue(report.startsWith("seed 5: the output differs\nfirst difference at byte 0 "), report);
        assertTrue(report.contains("- 00000000  47 4e 55 0a "), report);
        assertTrue(report.contains("Generator version " + ProgramGenerator.VERSION + ", size 20\n"), report);
        assertTrue(report.contains(":cli:run --args=\"replay --seed 5 --size 20\"\n"), report);
        assertTrue(report.contains(":cli:run --args=\"shrink --seed 5 --size 20\"\n"), report);
    }

    @Test
    void theUsualSizeIsNotInTheCommand() {
        assertTrue(ReplayCommands.replay(7, Recipe.DEFAULT).endsWith("--args=\"replay --seed 7\""));
        assertTrue(ReplayCommands.shrink(7, new Recipe(Profile.REALISTIC, 300))
                .endsWith("--args=\"shrink --seed 7 --profile realistic\""));
        assertTrue(ReplayCommands.replay(7, new Recipe(Profile.REALISTIC, 60))
                .endsWith("--args=\"replay --seed 7 --profile realistic --size 60\""));
    }

    @Test
    void filesFromAnEarlierRunAreGone(@TempDir Path root) throws IOException {
        Path folder = write(root);
        Files.writeString(folder.resolve("shrunk.cbl"), "old");
        write(root);
        assertFalse(Files.exists(folder.resolve("shrunk.cbl")));
    }
}

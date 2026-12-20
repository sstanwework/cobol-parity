package cobolparity.oracle.fuzz;

import cobolparity.oracle.generator.ProgramGenerator;
import cobolparity.oracle.generator.Recipe;
import cobolparity.oracle.generator.SourceProgram;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

/** Keeps what is needed to look into a finding, in one folder per seed. */
final class FailureFolder {
    private final Path root;

    FailureFolder(Path root) {
        this.root = root;
    }

    private Path folder(long seed) {
        return root.resolve("seed-" + seed);
    }

    /** Writes the folder for a finding, replacing one from an earlier run. Returns the folder. */
    Path write(long seed, Recipe recipe, Trial trial, Finding finding) {
        Path folder = folder(seed);
        try {
            Files.createDirectories(folder);
            try (Stream<Path> old = Files.list(folder)) {
                for (Path file : old.toList()) {
                    Files.delete(file);
                }
            }
            Files.write(folder.resolve("program.cbl"), trial.program().source());
            Files.write(folder.resolve("program-with-storage-shown.cbl"), trial.program().sourceWithStorageShown());
            Files.writeString(folder.resolve("gnucobol.messages"), trial.reference().compilerMessages());
            if (trial.reference().run().isPresent()) {
                Files.write(folder.resolve("gnucobol.stdout"), trial.reference().run().get().stdout());
            }
            if (trial.ours().isPresent()) {
                Trial.Ours ours = trial.ours().get();
                Files.write(folder.resolve("cobol-parity.stdout"), ours.result().stdout());
                Files.write(folder.resolve("cobol-parity.storage"), ours.storage());
                if (trial.withStorage().run().isPresent()) {
                    Files.write(folder.resolve("gnucobol.storage"),
                            SideBySide.storage(ours, trial.withStorage().run().get()));
                }
            }
            Files.writeString(folder.resolve("report.txt"), report(seed, recipe, finding));
        } catch (IOException e) {
            throw new UncheckedIOException("cannot write " + folder, e);
        }
        return folder;
    }

    /**
     * Adds the reduced program to the folder of its seed, and the programs that failed in another way.
     * Returns the folder.
     */
    Path writeShrunk(long seed, SourceProgram original, Shrinker.Shrunk shrunk) {
        Path folder = folder(seed);
        try {
            Files.createDirectories(folder);
            Files.write(folder.resolve("shrunk.cbl"), shrunk.program().source());
            Files.writeString(folder.resolve("shrunk.txt"), report(original, shrunk));
            for (int i = 0; i < shrunk.others().size(); i++) {
                Files.write(folder.resolve(otherName(i)), shrunk.others().get(i).program().source());
            }
        } catch (IOException e) {
            throw new UncheckedIOException("cannot write " + folder, e);
        }
        return folder;
    }

    private static String otherName(int index) {
        return "other-" + (index + 1) + ".cbl";
    }

    /** What a person has to know about the finding, with the commands that repeat and reduce it. */
    static String report(long seed, Recipe recipe, Finding finding) {
        return "seed " + seed + ": " + describe(finding) + "\n"
                + finding.explanation()
                + (finding.kind().dependsOnMemory()
                        ? "The result may depend on what is in memory. Then there is nothing to match.\n"
                        : "")
                + "Generator version " + ProgramGenerator.VERSION + ", " + recipe + "\n"
                + "Replay: " + ReplayCommands.replay(seed, recipe) + "\n"
                + "Shrink: " + ReplayCommands.shrink(seed, recipe) + "\n";
    }

    /** What came out of reducing a program, with the new program. */
    static String report(SourceProgram original, Shrinker.Shrunk shrunk) {
        StringBuilder report = new StringBuilder();
        report.append("Before: ").append(Shrinker.describe(original)).append('\n');
        report.append("After:  ").append(Shrinker.describe(shrunk.program())).append('\n');
        report.append("Programs tried: ").append(shrunk.tried()).append("\n\n");
        report.append(new String(shrunk.program().source(), StandardCharsets.US_ASCII)).append('\n');
        report.append(describe(shrunk.finding())).append('\n').append(shrunk.finding().explanation());
        if (!shrunk.repeats()) {
            report.append("Run once more, this program did not fail again. Its result is not stable.\n");
        }
        for (int i = 0; i < shrunk.others().size(); i++) {
            report.append("On the way, ").append(otherName(i)).append(" failed in another way: ")
                    .append(describe(shrunk.others().get(i).finding())).append('\n');
        }
        return report.toString();
    }

    private static String describe(Finding finding) {
        return finding.kind().description()
                + (finding.signature().isEmpty() ? "" : " (" + finding.signature() + ")");
    }
}

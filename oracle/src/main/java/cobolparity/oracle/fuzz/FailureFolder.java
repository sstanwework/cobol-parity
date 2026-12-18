package cobolparity.oracle.fuzz;

import cobolparity.oracle.generator.ProgramGenerator;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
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
    Path write(long seed, int size, Trial trial, Finding finding) {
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
            Files.writeString(folder.resolve("report.txt"), report(seed, size, finding));
        } catch (IOException e) {
            throw new UncheckedIOException("cannot write " + folder, e);
        }
        return folder;
    }

    /** Adds the reduced program to the folder of its seed. */
    Path writeShrunk(long seed, byte[] source, List<String> notes) {
        Path file = folder(seed).resolve("shrunk.cbl");
        try {
            Files.createDirectories(file.getParent());
            Files.write(file, source);
            Files.write(folder(seed).resolve("shrunk.txt"), String.join("\n", notes).concat("\n")
                    .getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException("cannot write " + file, e);
        }
        return file;
    }

    /** What a person has to know about the finding, with the commands that repeat and reduce it. */
    static String report(long seed, int size, Finding finding) {
        return "seed " + seed + ": " + finding.kind().description()
                + (finding.signature().isEmpty() ? "" : " (" + finding.signature() + ")") + "\n"
                + finding.explanation()
                + (finding.kind().dependsOnMemory()
                        ? "The result may depend on what is in memory. Then there is nothing to match.\n"
                        : "")
                + "Generator version " + ProgramGenerator.VERSION + ", size " + size + "\n"
                + "Replay: " + ReplayCommands.replay(seed, size) + "\n"
                + "Shrink: " + ReplayCommands.shrink(seed, size) + "\n";
    }
}

package cobolparity.oracle.fuzz;

import cobolparity.oracle.Oracle;
import cobolparity.oracle.coverage.RuleCoverage;
import cobolparity.oracle.generator.ProgramGenerator;
import cobolparity.oracle.generator.Recipe;
import cobolparity.oracle.generator.SourceProgram;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Runs the programs of a range of seeds on both sides. */
public final class Fuzzer {
    /** How many programs share one call to GnuCOBOL. */
    private static final int BATCH = 100;

    private final SideBySide sides;
    private final FailureFolder failures;
    private final Consumer<String> progress;

    /**
     * @param failures where to write a folder for each finding
     * @param progress receives text for the person who waits, each piece with a line feed at its end
     */
    public Fuzzer(Oracle oracle, Path failures, Consumer<String> progress) {
        this.sides = new SideBySide(oracle);
        this.failures = new FailureFolder(failures);
        this.progress = progress;
    }

    /**
     * The outcome of a range of seeds.
     *
     * @param failedSeeds the seeds with a finding, in order
     * @param coverage the rules exercised by the programs that our side could run
     */
    public record Campaign(int programs, List<Long> failedSeeds, RuleCoverage coverage) {}

    /** Runs {@code count} programs, starting with the one for {@code startSeed}. */
    public Campaign run(long startSeed, int count, Recipe recipe) {
        List<Long> failedSeeds = new ArrayList<>();
        RuleCoverage coverage = new RuleCoverage();
        for (int done = 0; done < count; ) {
            int batch = Math.min(BATCH, count - done);
            List<SourceProgram> programs = new ArrayList<>();
            for (int i = 0; i < batch; i++) {
                programs.add(ProgramGenerator.generate(startSeed + done + i, recipe));
            }
            List<Trial> trials = sides.run(programs);
            for (int i = 0; i < batch; i++) {
                long seed = startSeed + done + i;
                Trial trial = trials.get(i);
                if (trial.ours().isPresent()) {
                    coverage.add(RuleCoverage.rulesIn(trial.program().source()));
                }
                if (trial.finding().isPresent()) {
                    failedSeeds.add(seed);
                    report(seed, recipe, trial);
                }
            }
            done += batch;
            progress.accept(done + " of " + count + " programs, " + failedSeeds.size() + " findings\n");
        }
        return new Campaign(count, failedSeeds, coverage);
    }

    /** Runs the program of one seed again. Returns whether it has a finding. */
    public boolean replay(long seed, Recipe recipe) {
        Trial trial = sides.run(List.of(ProgramGenerator.generate(seed, recipe))).getFirst();
        if (trial.finding().isEmpty()) {
            progress.accept("seed " + seed + ": both sides agree\n");
            return false;
        }
        report(seed, recipe, trial);
        return true;
    }

    /**
     * Reduces the program of one seed for as long as it fails in the same way. Returns whether it has a
     * finding.
     */
    public boolean shrink(long seed, Recipe recipe) {
        Trial trial = sides.run(List.of(ProgramGenerator.generate(seed, recipe))).getFirst();
        if (trial.finding().isEmpty()) {
            progress.accept("seed " + seed + ": both sides agree, there is nothing to shrink\n");
            return false;
        }
        report(seed, recipe, trial);
        Shrinker.Shrunk shrunk = Shrinker.shrink(sides, trial.program(), trial.finding().get(), progress);
        Path folder = failures.writeShrunk(seed, trial.program(), shrunk);
        progress.accept(FailureFolder.report(trial.program(), shrunk) + "Files: " + folder + "\n");
        return true;
    }

    private void report(long seed, Recipe recipe, Trial trial) {
        Finding finding = trial.finding().orElseThrow();
        Path folder = failures.write(seed, recipe, trial, finding);
        progress.accept(FailureFolder.report(seed, recipe, finding) + "Files: " + folder + "\n");
    }
}

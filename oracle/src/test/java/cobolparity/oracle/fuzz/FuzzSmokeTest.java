package cobolparity.oracle.fuzz;

import static org.junit.jupiter.api.Assertions.assertEquals;

import cobolparity.oracle.Oracle;
import cobolparity.oracle.generator.Profile;
import cobolparity.oracle.generator.Recipe;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * The programs of 300 fixed seeds give the same result on both sides, and each rule in docs/semantics-notes.md
 * changes the result of at least 35 of them, so that a break in any rule shows here. Larger campaigns run on a
 * schedule.
 */
@Tag("oracle")
class FuzzSmokeTest {
    private static final long START_SEED = 1;
    private static final int PROGRAMS = 300;
    /** With fewer statements, some rules would turn up in only a few of the programs. */
    private static final int SIZE = 150;
    /** How many of the programs each rule has to change the result of. */
    private static final int LEAST_PROGRAMS_PER_RULE = 35;

    @Test
    void fixedSeedsAgreeAndExerciseEveryRule() {
        Path failures = Path.of(System.getProperty("cobolparity.corpus")).resolveSibling("build").resolve("fuzz");
        StringBuilder report = new StringBuilder();
        Fuzzer.Campaign campaign = new Fuzzer(Oracle.open(), failures, report::append)
                .run(START_SEED, PROGRAMS, new Recipe(Profile.RULES, SIZE));
        assertEquals(List.of(), campaign.failedSeeds(), report::toString);
        assertEquals(List.of(), campaign.coverage().missing(), campaign.coverage()::report);
        assertEquals(
                List.of(), campaign.coverage().rarerThan(LEAST_PROGRAMS_PER_RULE), campaign.coverage()::report);
    }
}

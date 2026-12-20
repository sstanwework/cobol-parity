package cobolparity.cli;

import cobolparity.engine.RunStoppedException;
import cobolparity.frontend.UnsupportedFeatureException;
import cobolparity.oracle.Oracle;
import cobolparity.oracle.coverage.RuleCoverage;
import cobolparity.oracle.fuzz.Fuzzer;
import cobolparity.oracle.generator.Profile;
import cobolparity.oracle.generator.ProgramGenerator;
import cobolparity.oracle.generator.Recipe;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** The commands about generated programs. Their arguments are options with a number each, or with a profile. */
final class GeneratedPrograms {
    /** The commands and the options each one needs. All of them also take {@code --size} and {@code --profile}. */
    private static final Map<String, List<String>> COMMANDS = Map.of(
            "fuzz", List.of("--start-seed", "--count"),
            "coverage", List.of("--start-seed", "--count"),
            "replay", List.of("--seed"),
            "shrink", List.of("--seed"));
    private static final String SIZE = "--size";
    private static final String PROFILE = "--profile";
    private static final String PROFILES =
            Stream.of(Profile.values()).map(Profile::word).collect(Collectors.joining(" or "));

    /** Relative to where the command runs, which is the repository root with {@code ./gradlew :cli:run}. */
    private static final Path FAILURES = Path.of("build", "fuzz");

    private final OutputStream stdout;

    private GeneratedPrograms(OutputStream stdout) {
        this.stdout = stdout;
    }

    static boolean isCommand(String command) {
        return COMMANDS.containsKey(command);
    }

    /**
     * Carries out a command.
     *
     * @param args the command and its options
     * @return whether there was a finding
     * @throws IllegalArgumentException if the options are wrong, with a message that says what is wrong
     */
    static boolean execute(String[] args, OutputStream stdout) throws IOException {
        Map<String, String> options = options(args);
        Map<String, Long> numbers = numbers(options);
        for (String name : COMMANDS.get(args[0])) {
            if (!numbers.containsKey(name)) {
                throw new IllegalArgumentException(args[0] + " needs " + name);
            }
        }
        Profile profile = profile(options.getOrDefault(PROFILE, Profile.RULES.word()));
        numbers.putIfAbsent(SIZE, (long) profile.defaultSize());
        Recipe recipe = new Recipe(profile, (int) atLeastOne(numbers, SIZE));
        GeneratedPrograms commands = new GeneratedPrograms(stdout);
        try {
            return switch (args[0]) {
                case "fuzz" ->
                    commands.fuzz(numbers.get("--start-seed"), (int) atLeastOne(numbers, "--count"), recipe);
                case "coverage" ->
                    commands.coverage(numbers.get("--start-seed"), (int) atLeastOne(numbers, "--count"), recipe);
                case "replay" -> commands.fuzzer().replay(numbers.get("--seed"), recipe);
                case "shrink" -> commands.fuzzer().shrink(numbers.get("--seed"), recipe);
                default -> throw new IllegalArgumentException("unknown command " + args[0]);
            };
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
    }

    // Options are only looked up by name, so the order in these maps does not matter.

    private static Map<String, String> options(String[] args) {
        Map<String, String> options = new HashMap<>();
        for (int i = 1; i < args.length; i += 2) {
            String name = args[i];
            if (!COMMANDS.get(args[0]).contains(name) && !name.equals(SIZE) && !name.equals(PROFILE)) {
                throw new IllegalArgumentException(args[0] + " has no option " + name);
            }
            if (i + 1 == args.length) {
                throw new IllegalArgumentException(name + " needs " + (name.equals(PROFILE) ? PROFILES : "a number"));
            }
            if (options.put(name, args[i + 1]) != null) {
                throw new IllegalArgumentException(name + " is there twice");
            }
        }
        return options;
    }

    private static Map<String, Long> numbers(Map<String, String> options) {
        Map<String, Long> numbers = new HashMap<>();
        options.forEach((name, value) -> {
            if (!name.equals(PROFILE)) {
                try {
                    numbers.put(name, Long.parseLong(value));
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException(name + " needs a number, not " + value, e);
                }
            }
        });
        return numbers;
    }

    private static Profile profile(String word) {
        return Profile.of(word)
                .orElseThrow(() -> new IllegalArgumentException(PROFILE + " needs " + PROFILES + ", not " + word));
    }

    private static long atLeastOne(Map<String, Long> options, String name) {
        long value = options.get(name);
        if (value < 1 || value > Integer.MAX_VALUE) {
            throw new IllegalArgumentException(name + " has to be from 1 to " + Integer.MAX_VALUE);
        }
        return value;
    }

    private boolean fuzz(long startSeed, int count, Recipe recipe) {
        Fuzzer fuzzer = fuzzer();
        print(title(startSeed, count, recipe));
        long start = System.nanoTime();
        Fuzzer.Campaign campaign = fuzzer.run(startSeed, count, recipe);
        // The time is for information. Nothing depends on it.
        double minutes = (System.nanoTime() - start) / 60e9;
        print(campaign.failedSeeds().isEmpty()
                ? "identical: both sides agree on every program\n"
                : "findings for the seeds " + campaign.failedSeeds() + "\n");
        print(Math.round(count / minutes) + " programs per minute\n");
        return !campaign.failedSeeds().isEmpty();
    }

    private boolean coverage(long startSeed, int count, Recipe recipe) {
        print(title(startSeed, count, recipe));
        RuleCoverage coverage = new RuleCoverage();
        for (int i = 0; i < count; i++) {
            long seed = startSeed + i;
            try {
                coverage.add(RuleCoverage.rulesIn(ProgramGenerator.generate(seed, recipe).source()));
            } catch (UnsupportedFeatureException e) {
                print("seed " + seed + ": the front end rejects the program: " + e.getMessage() + "\n");
                return true;
            } catch (RunStoppedException e) {
                print("seed " + seed + ": " + e.getMessage() + "\n");
                return true;
            }
        }
        print(coverage.report());
        return false;
    }

    private static String title(long startSeed, int count, Recipe recipe) {
        return "seeds " + startSeed + " to " + (startSeed + count - 1) + ", " + recipe + ", generator version "
                + ProgramGenerator.VERSION + "\n";
    }

    private Fuzzer fuzzer() {
        return new Fuzzer(Oracle.open(), FAILURES, this::print);
    }

    /** Writes text at once, because someone may be waiting for it. */
    private void print(String text) {
        try {
            stdout.write(text.getBytes(StandardCharsets.UTF_8));
            stdout.flush();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}

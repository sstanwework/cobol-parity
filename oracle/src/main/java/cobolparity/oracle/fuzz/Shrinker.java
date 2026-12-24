package cobolparity.oracle.fuzz;

import cobolparity.oracle.fuzz.Finding.Kind;
import cobolparity.oracle.generator.SourceProgram;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Reduces a failing program as long as it still fails in the same way. The same program always gives the
 * same result: what to try comes in a fixed order and in groups of a fixed size, and the first one of a
 * group that still fails is taken.
 */
final class Shrinker {
    /** How many programs are tried in one go. With more, most of them would be wasted once one fails. */
    private static final int GROUP = 24;

    private final Judge judge;
    private final Consumer<String> progress;

    private SourceProgram current;
    private Finding finding;
    /** Hashes of the sources that were run. Only ever asked whether it holds one, so it needs no order. */
    private final Set<String> tried = new HashSet<>();
    /**
     * The findings of sources that failed as the program did, but came up behind another one that did too, by their
     * hashes. One of them can come up again once the program is smaller, and then it is taken without a second run.
     */
    private final Map<String, Finding> failedTheSameWay = new HashMap<>();
    private final List<Other> others = new ArrayList<>();

    private Shrinker(Judge judge, SourceProgram program, Finding finding, Consumer<String> progress) {
        this.judge = judge;
        this.current = program;
        this.finding = finding;
        this.progress = progress;
        tried.add(hash(text(program)));
    }

    /** A program that came up on the way and fails in another way. */
    record Other(SourceProgram program, Finding finding) {}

    /**
     * @param program the reduced program
     * @param finding what is wrong with it
     * @param repeats whether it failed again when it was run once more at the end
     * @param others the smallest program seen for each other way to fail
     * @param tried how many programs were run
     */
    record Shrunk(SourceProgram program, Finding finding, boolean repeats, List<Other> others, int tried) {}

    /**
     * Reduces a program.
     *
     * @param finding what is wrong with the program
     * @param progress receives text for the person who waits, each piece with a line feed at its end
     */
    static Shrunk shrink(Judge judge, SourceProgram program, Finding finding, Consumer<String> progress) {
        Shrinker shrinker = new Shrinker(judge, program, finding, progress);
        boolean smaller = true;
        while (smaller) {
            // Once something got smaller, a step that did not work before may work.
            smaller = shrinker.useEverySimplification();
        }
        Optional<Finding> again = judge.judge(List.of(shrinker.current)).getFirst();
        return new Shrunk(
                shrinker.current,
                shrinker.finding,
                again.isPresent() && again.get().sameFailureAs(finding),
                List.copyOf(shrinker.others),
                shrinker.tried.size());
    }

    /** Uses each simplification as often as it works. Returns whether the program got smaller. */
    private boolean useEverySimplification() {
        boolean smaller = false;
        for (Function<SourceProgram, List<SourceProgram>> simplification : Simplifications.ALL) {
            while (replaceByOneOf(mended(simplification.apply(current)))) {
                smaller = true;
            }
        }
        return smaller;
    }

    /** The programs with their REDEFINES mended: taking items away can leave one without the item that it redefines. */
    private static List<SourceProgram> mended(List<SourceProgram> candidates) {
        return candidates.stream().map(program -> program.withItems(ItemTree.mended(program.items()))).toList();
    }

    /** Takes the first candidate that fails as the current program does. Returns whether there was one. */
    private boolean replaceByOneOf(List<SourceProgram> candidates) {
        ProgramSize limit = ProgramSize.of(current);
        String currentText = text(current);
        List<SourceProgram> group = new ArrayList<>();
        for (SourceProgram candidate : candidates) {
            if (ProgramSize.of(candidate).compareTo(limit) < 0) {
                String text = text(candidate);
                if (text.equals(currentText)) {
                    // What went did not show, such as the layout of a token that is not there. So it still fails.
                    if (group.isEmpty() || !replaceByOneOfGroup(group)) {
                        current = candidate;
                    }
                    return true;
                }
                String hash = hash(text);
                Finding known = failedTheSameWay.get(hash);
                if (known != null) {
                    // It failed as the program does, and it is smaller now. The ones in front of it come first.
                    if (group.isEmpty() || !replaceByOneOfGroup(group)) {
                        current = candidate;
                        finding = known;
                        progress.accept(describe(current) + "\n");
                    }
                    return true;
                }
                if (tried.add(hash)) {
                    group.add(candidate);
                }
            }
            if (group.size() == GROUP) {
                if (replaceByOneOfGroup(group)) {
                    return true;
                }
                group.clear();
            }
        }
        return !group.isEmpty() && replaceByOneOfGroup(group);
    }

    private boolean replaceByOneOfGroup(List<SourceProgram> group) {
        List<Optional<Finding>> findings = judge.judge(List.copyOf(group));
        boolean replaced = false;
        for (int i = 0; i < group.size(); i++) {
            if (findings.get(i).isEmpty()) {
                continue;
            }
            Finding found = findings.get(i).get();
            if (!found.sameFailureAs(finding)) {
                remember(group.get(i), found);
            } else if (!replaced) {
                replaced = true;
                current = group.get(i);
                finding = found;
            } else {
                failedTheSameWay.put(hash(text(group.get(i))), found);
            }
        }
        if (replaced) {
            progress.accept(describe(current) + "\n");
        }
        return replaced;
    }

    private void remember(SourceProgram program, Finding other) {
        if (other.kind() == Kind.REJECTED_BY_FRONT_END) {
            // The front end decides what is in the subset, and this program is not.
            return;
        }
        if (other.kind() == Kind.STOPPED_ON_OUR_SIDE) {
            // What ends a loop can go before the loop does.
            return;
        }
        for (int i = 0; i < others.size(); i++) {
            if (others.get(i).finding().sameFailureAs(other)) {
                if (ProgramSize.of(program).compareTo(ProgramSize.of(others.get(i).program())) < 0) {
                    others.set(i, new Other(program, other));
                }
                return;
            }
        }
        others.add(new Other(program, other));
    }

    /** The size of a program as people count it. */
    static String describe(SourceProgram program) {
        byte[] source = program.source();
        long lines = text(program).lines().count();
        return "statements " + ProgramSize.of(program).statements() + ", items " + program.items().size() + ", lines "
                + lines + ", bytes " + source.length;
    }

    private static String text(SourceProgram program) {
        return new String(program.source(), StandardCharsets.US_ASCII);
    }

    /** Short enough to keep for thousands of programs. */
    private static String hash(String source) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(source.getBytes(StandardCharsets.US_ASCII));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}

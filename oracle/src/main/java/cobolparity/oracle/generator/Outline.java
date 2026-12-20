package cobolparity.oracle.generator;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The paragraphs and sections that a program is going to have. All of them have their names and limits before the first
 * statement is drawn, so a statement can lead to one that is still to come.
 *
 * <p>The run of a generated program has to end, and soon. Drawn statements lead forward only, and every part has an
 * allowance: the most steps that it can take each time the run gets there, including everything it performs. A range
 * that is sure to come back takes as many steps as its parts do. Any other one can run on to the end of the program, so
 * it counts with everything from its start on.
 */
final class Outline {
    /** What a passage may take. Its jumps back are behind counters that nothing sets back. */
    private static final int STEPS_OF_PASSAGE_PART = 100;
    /** A statement with its tests and its jumps. One with many branches has at least as many statements in them. */
    static final int STEPS_PER_STATEMENT = 4;
    /** How many statements a part can have more than it was meant to have, because a passage was too long. */
    static final int EXTRA_STATEMENTS = 14;
    /** What a part can get for its loops and for what it performs. */
    private static final List<Integer> SPARE = List.of(100, 500, 3000, 10_000);
    private static final int ATTEMPTS = 6;
    private static final int NEAR = 3;

    /**
     * A header and the statements behind it, or the ones in front of the first header.
     *
     * @param name empty in front of the first header
     * @param passage the statements, if they belong to a passage
     * @param statements how many are to be drawn if not, apart from the one for the counter
     * @param isWild whether it can leave a PERFORM open
     * @param furthest the last part that it can jump to
     * @param leavesSection whether it can have an EXIT SECTION
     * @param counter an item to which it adds 1 at its start, if there is one
     */
    record Part(
            String name,
            boolean isSection,
            Optional<List<SourceStatement>> passage,
            int statements,
            boolean isWild,
            int furthest,
            boolean leavesSection,
            Optional<String> counter) {
        Part withReach(boolean isWild, int furthest, boolean leavesSection) {
            return new Part(name, isSection, passage, statements, isWild, furthest, leavesSection, counter);
        }
    }

    /** What a PERFORM runs. @param last the same as {@code first} if there is no THRU. It can stand in front of it */
    record Range(int first, int last) {}

    private final Choices choices;
    private final List<Part> parts;
    private final long[] allowances;
    /** What is left of each allowance when every statement has got its few steps. */
    private final long[] spare;

    /**
     * @param mostSteps how many steps the whole program can take, apart from jumps back
     * @param stepsAtEnd how many of them the end of the run takes. It can stand behind the first part or the last one
     */
    Outline(Choices choices, List<Part> parts, long mostSteps, long stepsAtEnd) {
        this.choices = choices;
        this.parts = List.copyOf(parts);
        this.allowances = new long[parts.size()];
        this.spare = new long[parts.size()];
        for (int i = 0; i < parts.size(); i++) {
            allowances[i] = least(parts.get(i)) + (i == 0 || i == parts.size() - 1 ? stepsAtEnd : 0);
        }
        long left = Math.max(0, mostSteps - stepsToTheEnd(0));
        for (int i = parts.size() - 1; i >= 0; i--) {
            if (parts.get(i).passage().isEmpty()) {
                // What stands in front can perform what is behind it.
                spare[i] = Math.min(left, choices.pick(SPARE));
                allowances[i] += spare[i];
                left -= spare[i];
            }
        }
    }

    private static long least(Part part) {
        return part.passage().isPresent()
                ? STEPS_OF_PASSAGE_PART
                : (long) STEPS_PER_STATEMENT * (1 + part.statements() + EXTRA_STATEMENTS);
    }

    /** How many steps a run can take from the start of a part to the end of the program. */
    private long stepsToTheEnd(int part) {
        long steps = 0;
        for (int i = part; i < parts.size(); i++) {
            steps += allowances[i];
        }
        return steps;
    }

    /**
     * Lets the first part perform the ranges one after the other, if that does not take too many steps.
     *
     * @param mostSteps how many steps the whole program can take with them
     */
    boolean allowCalls(List<Range> calls, long mostSteps) {
        long steps = calls.stream().mapToLong(call -> steps(call) + STEPS_PER_STATEMENT).sum();
        if (stepsToTheEnd(0) + steps > mostSteps) {
            return false;
        }
        allowances[0] += steps;
        return true;
    }

    List<Part> parts() {
        return parts;
    }

    /** How many steps a part can take besides a few for each of its statements. */
    long spareSteps(int part) {
        return spare[part];
    }

    /** Whether the first section comes soon after the start of the program. */
    boolean sectionIsNear() {
        return parts.stream().limit(1 + NEAR).anyMatch(Part::isSection);
    }

    // Ranges

    /** The last part of the section that a part belongs to. */
    private int lastOfSection(int part) {
        int last = part;
        while (last + 1 < parts.size() && !parts.get(last + 1).isSection()) {
            last++;
        }
        return last;
    }

    /** The last part of a range. A section counts with all its paragraphs. */
    private int end(Range range) {
        return parts.get(range.last()).isSection() ? lastOfSection(range.last()) : range.last();
    }

    /** Whether the run is sure to come back when it has gone through the range, and not to run on. */
    private boolean comesBack(Range range) {
        int end = end(range);
        boolean endsWithSection = parts.get(range.last()).isSection();
        for (int i = range.first(); i <= end; i++) {
            Part part = parts.get(i);
            int lastOfSection = lastOfSection(i);
            boolean goesPast = lastOfSection > end || lastOfSection == end && !endsWithSection;
            if (part.isWild() || part.furthest() > end || part.leavesSection() && goesPast) {
                return false;
            }
        }
        return end >= range.first();
    }

    /** How many steps it can take to run a range once. */
    long steps(Range range) {
        if (!comesBack(range)) {
            return stepsToTheEnd(range.first());
        }
        long steps = 0;
        for (int i = range.first(); i <= end(range); i++) {
            steps += allowances[i];
        }
        return steps;
    }

    /** A range that starts behind {@code from} and takes no more than {@code mostSteps}, if one turns up. */
    Optional<Range> range(int from, long mostSteps) {
        for (int attempt = 0; attempt < ATTEMPTS && from + 1 < parts.size(); attempt++) {
            int first = Math.min(
                    choices.between(from + 1, parts.size() - 1), choices.between(from + 1, parts.size() - 1));
            int last = switch (choices.below(8)) {
                case 0, 1, 2 -> Math.min(parts.size() - 1, first + choices.between(1, 3));
                // There is no name for what stands in front of the first header.
                case 3 -> choices.between(1, parts.size() - 1);
                default -> first;
            };
            Range range = new Range(first, last);
            if ((parts.get(from).isWild() || comesBack(range)) && steps(range) <= mostSteps) {
                return Optional.of(range);
            }
        }
        return Optional.empty();
    }

    /** A part that a GO TO can lead to, if there is one. */
    Optional<Integer> target(int from) {
        int furthest = parts.get(from).furthest();
        return furthest == from ? Optional.empty() : Optional.of(choices.between(from + 1, furthest));
    }

    // Names

    /** The name of a part as it is written in another one. */
    SourceProcedure.Name name(int part, int from) {
        String name = parts.get(part).name();
        int section = section(part);
        boolean canBeQualified = !parts.get(part).isSection() && section >= 0 && alike(name, parts.get(section).name());
        boolean isUnique = parts.stream().filter(other -> other.name().equals(name)).count() == 1;
        boolean needsQualifier = !isUnique && section != section(from);
        return new SourceProcedure.Name(
                name,
                needsQualifier || canBeQualified && choices.oneIn(5)
                        ? choices.pick(List.of("OF ", "IN ")) + parts.get(section).name()
                        : "");
    }

    /** The section that a part belongs to, or -1 in front of the first one. */
    private int section(int part) {
        int section = part;
        while (section >= 0 && !parts.get(section).isSection()) {
            section--;
        }
        return section;
    }

    /** Whether both names consist of digits only, or none of them. A section can qualify no other name. */
    static boolean alike(String name, String section) {
        return isNumber(name) == isNumber(section);
    }

    static boolean isNumber(String name) {
        return name.chars().allMatch(Character::isDigit);
    }

    /**
     * The names of paragraphs that a paragraph of the last section can have as well. Each of them is qualified in other
     * sections then.
     */
    static List<String> namesToRepeat(List<Part> parts) {
        List<String> names = new ArrayList<>();
        List<String> inThisSection = new ArrayList<>();
        String section = "";
        for (Part part : parts) {
            if (part.isSection()) {
                section = part.name();
                names.addAll(inThisSection);
                inThisSection.clear();
            } else if (!section.isEmpty() && alike(part.name(), section)) {
                inThisSection.add(part.name());
            }
        }
        names.removeAll(inThisSection);
        String last = section;
        names.removeIf(name -> !alike(name, last));
        return names;
    }
}

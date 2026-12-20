package cobolparity.oracle.generator;

import cobolparity.oracle.generator.Outline.Part;
import cobolparity.oracle.generator.Outline.Range;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Draws which paragraphs and sections a program gets, and which of them are passages. */
final class OutlineGenerator {
    /** What the program has for its paragraphs. */
    interface Program extends ParagraphPassages.Names {
        /** Paragraphs that belong together, with at most that many statements. Nothing if they are too long. */
        Optional<List<SourceProcedure>> passage(int mostStatements);
    }

    /** With fewer statements left, hardly any passage fits. */
    private static final int SHORTEST_PASSAGE = 7;

    /**
     * @param calls what the statements in front of the first header perform, if they run the rest of the program in
     *     this way. Otherwise the run goes on from each part to the next one
     */
    record Drawn(Outline outline, List<Range> calls) {}

    private final Choices choices;
    private final Program program;
    private final List<Part> parts = new ArrayList<>();
    /** What a program performs if it calls each thing on its own. */
    private final List<Range> groups = new ArrayList<>();

    OutlineGenerator(Choices choices, Program program) {
        this.choices = choices;
        this.program = program;
    }

    /** @param mostSteps how many steps the program can take, apart from jumps back */
    static Drawn withoutParagraphs(Choices choices, int statements, long mostSteps, long stepsAtEnd) {
        Part only = new Part("", false, Optional.empty(), statements, true, 0, true, Optional.empty());
        return new Drawn(new Outline(choices, List.of(only), mostSteps, stepsAtEnd), List.of());
    }

    /**
     * @param statements how many statements there are for all parts together
     * @param mostSteps how many steps the program can take, apart from jumps back
     */
    Drawn draw(int statements, long mostSteps, long stepsAtEnd) {
        boolean isCalled = statements > 1 && choices.oneIn(4);
        int call = isCalled ? 1 : 0;
        int longest = 2 + statements / 5;
        int left = statements;
        left -= add("", false, choices.oneIn(4) ? 0 : choices.between(1, Math.min(statements - call, longest)));
        do {
            left -= call;
            int first = parts.size();
            if (left >= SHORTEST_PASSAGE && choices.below(5) < 2) {
                Optional<List<SourceProcedure>> passage = program.passage(left);
                if (passage.isPresent()) {
                    left -= addPassage(passage.get());
                    addGroup(first);
                    continue;
                }
            }
            boolean isSection = choices.oneIn(5);
            do {
                // Now and then there is nothing behind a header.
                int wanted = choices.oneIn(10) ? 0 : Math.min(Math.max(0, left), choices.between(1, longest));
                left -= add(name(isSection && parts.size() == first), isSection && parts.size() == first, wanted);
            } while (left > 0 && choices.oneIn(3));
            addGroup(first);
        } while (left > 0);
        Outline outline = new Outline(choices, withReach(), mostSteps, stepsAtEnd);
        boolean calls = isCalled && outline.allowCalls(groups, 2 * mostSteps);
        return new Drawn(outline, calls ? groups : List.of());
    }

    /** The parts from {@code first} on belong together. */
    private void addGroup(int first) {
        groups.add(new Range(first, parts.size() - 1));
    }

    private String name(boolean isSection) {
        List<String> names = isSection || !choices.oneIn(6) ? List.of() : Outline.namesToRepeat(parts);
        return names.isEmpty() ? program.paragraph() : choices.pick(names);
    }

    private int add(String name, boolean isSection, int statements) {
        Optional<String> counter = !name.isEmpty() && statements > 1 && choices.oneIn(3)
                ? program.counter()
                : Optional.empty();
        int others = statements - (counter.isPresent() ? 1 : 0);
        parts.add(new Part(name, isSection, Optional.empty(), others, false, 0, false, counter));
        return statements;
    }

    private int addPassage(List<SourceProcedure> passage) {
        int statements = 0;
        for (SourceProcedure procedure : passage) {
            parts.add(new Part(
                    procedure.name(), procedure.isSection(), Optional.of(procedure.statements()), 0, true, 0, true,
                    Optional.empty()));
            statements += Statements.count(procedure.statements());
        }
        return statements;
    }

    /** The parts, now that it is known how far each one can jump. */
    private List<Part> withReach() {
        int last = parts.size() - 1;
        List<Part> all = new ArrayList<>();
        for (int i = 0; i <= last; i++) {
            Part part = parts.get(i);
            boolean isWild = part.isWild() || choices.oneIn(3);
            int furthest = isWild ? last : Math.min(last, i + choices.between(0, 2));
            all.add(new Part(
                    part.name(), part.isSection(), part.passage(), part.statements(), isWild, furthest,
                    isWild || choices.oneIn(3), part.counter()));
        }
        return all;
    }
}

package cobolparity.oracle.coverage;

import cobolparity.ir.ArithmeticStatement;
import cobolparity.ir.Branch;
import cobolparity.ir.Choice;
import cobolparity.ir.Continue;
import cobolparity.ir.ControlStatement;
import cobolparity.ir.Display;
import cobolparity.ir.Initialize;
import cobolparity.ir.InlinePerform;
import cobolparity.ir.Move;
import cobolparity.ir.Procedure;
import cobolparity.ir.Program;
import cobolparity.ir.Statement;
import cobolparity.ir.StopRun;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Where each statement of a program stands, and how its paragraphs and sections belong together. */
final class Surroundings {
    /** The number of what stands in front of the first paragraph or section. */
    static final int IN_FRONT = -1;

    /** What a statement stands in directly. */
    private enum Kind {
        PARAGRAPH,
        PHRASE,
        BRANCH,
        LOOP
    }

    /**
     * @param procedure the number of the paragraph or section
     * @param loops the inline PERFORMs around the statement, the innermost last
     * @param hasNext whether another statement follows in the same phrase, branch, loop or paragraph
     */
    private record Place(int procedure, List<InlinePerform> loops, Kind kind, boolean hasNext) {
        Place in(Kind kind) {
            return new Place(procedure, loops, kind, false);
        }

        Place inside(InlinePerform loop) {
            List<InlinePerform> all = new ArrayList<>(loops);
            all.add(loop);
            return new Place(procedure, List.copyOf(all), Kind.LOOP, false);
        }
    }

    private final List<Procedure> procedures;
    /** Two statements can be equal, so this is about identity. */
    private final Map<Statement, Place> places = new IdentityHashMap<>();
    /** The last statements of the WHENs behind which the next one is tested, with their EVALUATEs. */
    private final Map<Statement, Choice> stayingInside = new IdentityHashMap<>();

    Surroundings(Program program) {
        procedures = program.procedures();
        note(program.statements(), new Place(IN_FRONT, List.of(), Kind.PARAGRAPH, false));
        for (int i = 0; i < procedures.size(); i++) {
            note(procedures.get(i).statements(), new Place(i, List.of(), Kind.PARAGRAPH, false));
        }
    }

    private void note(List<Statement> body, Place place) {
        for (int i = 0; i < body.size(); i++) {
            Statement statement = body.get(i);
            places.put(
                    statement, new Place(place.procedure(), place.loops(), place.kind(), i + 1 < body.size()));
            switch (statement) {
                case ArithmeticStatement arithmetic -> {
                    note(arithmetic.phrases().onSizeError(), place.in(Kind.PHRASE));
                    note(arithmetic.phrases().notOnSizeError(), place.in(Kind.PHRASE));
                }
                case Choice choice -> {
                    for (Branch branch : choice.branches()) {
                        note(branch.statements(), place.in(Kind.BRANCH));
                        if (branch.goesOn()) {
                            stayingInside.put(branch.statements().getLast(), choice);
                        }
                    }
                    note(choice.otherwise(), place.in(Kind.BRANCH));
                }
                case InlinePerform perform -> note(perform.statements(), place.inside(perform));
                case Display display -> {}
                case Move move -> {}
                case Initialize initialize -> {}
                case ControlStatement control -> {}
                case Continue nothing -> {}
                case StopRun stop -> {}
            }
        }
    }

    // Statements

    /** Whether another statement follows directly. */
    boolean hasNext(Statement statement) {
        return places.get(statement).hasNext();
    }

    /** Whether the statement stands directly in a SIZE ERROR phrase. */
    boolean isInPhrase(Statement statement) {
        return places.get(statement).kind() == Kind.PHRASE;
    }

    /** Whether the statement stands directly in a branch of an IF or EVALUATE. */
    boolean isInBranch(Statement statement) {
        return places.get(statement).kind() == Kind.BRANCH;
    }

    /** The EVALUATE in which the run stays behind the statement, if it is one at the end of a WHEN that does this. */
    Optional<Choice> staysIn(Statement statement) {
        return Optional.ofNullable(stayingInside.get(statement));
    }

    /** The inline PERFORMs around a statement, the innermost last. */
    List<InlinePerform> loopsAround(Statement statement) {
        return places.get(statement).loops();
    }

    /** The number of the paragraph or section, or {@link #IN_FRONT}. */
    int procedureOf(Statement statement) {
        return places.get(statement).procedure();
    }

    // Paragraphs and sections, by their number

    boolean isSection(int procedure) {
        return procedure != IN_FRONT && procedures.get(procedure).isSection();
    }

    /** Whether the next header behind something is that of a paragraph. */
    boolean isBeforeParagraph(int procedure) {
        return procedure + 1 < procedures.size() && !isSection(procedure + 1);
    }

    /** The section that something belongs to, or {@link #IN_FRONT} if it stands in front of the first one. */
    int sectionOf(int procedure) {
        int section = procedure;
        while (section != IN_FRONT && !isSection(section)) {
            section--;
        }
        return section;
    }

    /** The number of the first section behind something, or that of the last paragraph and 1. */
    int nextSection(int procedure) {
        int next = procedure + 1;
        while (next < procedures.size() && !isSection(next)) {
            next++;
        }
        return next;
    }

    /** How many there are. */
    int procedures() {
        return procedures.size();
    }
}

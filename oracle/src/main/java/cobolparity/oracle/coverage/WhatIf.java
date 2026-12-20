package cobolparity.oracle.coverage;

import cobolparity.engine.FinishedRun;
import cobolparity.engine.Interpreter;
import cobolparity.engine.RunObserver;
import cobolparity.ir.AlphanumericLiteral;
import cobolparity.ir.ArithmeticStatement;
import cobolparity.ir.Branch;
import cobolparity.ir.Choice;
import cobolparity.ir.Continue;
import cobolparity.ir.ControlStatement;
import cobolparity.ir.DataItem;
import cobolparity.ir.Display;
import cobolparity.ir.Move;
import cobolparity.ir.Program;
import cobolparity.ir.Statement;
import cobolparity.ir.StopRun;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Finds out whether something changes the end of a run. It runs the rest of the program twice: from what the items
 * hold, and from what they would hold otherwise.
 *
 * <p>No statement of the subset can run twice. So a statement alone says what is left of the program behind it.
 */
final class WhatIf {
    /** Where a statement stands. */
    private enum Place {
        PROGRAM,
        PHRASE,
        BRANCH
    }

    /**
     * @param hasNext whether another statement follows in the same phrase, branch or program
     * @param behind what runs after the statement and everything inside of it, if nothing ends the run
     */
    private record Position(Place place, boolean hasNext, List<Statement> behind) {}

    private final Program program;
    /** Two statements can be equal, so this is about identity. */
    private final Map<Statement, Position> positions = new IdentityHashMap<>();

    WhatIf(Program program) {
        this.program = program;
        note(program.statements(), Place.PROGRAM, List.of());
    }

    private void note(List<Statement> body, Place place, List<Statement> behindIt) {
        for (int i = 0; i < body.size(); i++) {
            List<Statement> behind = together(body.subList(i + 1, body.size()), behindIt);
            positions.put(body.get(i), new Position(place, i + 1 < body.size(), behind));
            switch (body.get(i)) {
                case ArithmeticStatement arithmetic -> {
                    note(arithmetic.phrases().onSizeError(), Place.PHRASE, behind);
                    note(arithmetic.phrases().notOnSizeError(), Place.PHRASE, behind);
                }
                case Choice choice -> {
                    for (Branch branch : choice.branches()) {
                        note(branch.statements(), Place.BRANCH, behind);
                    }
                    note(choice.otherwise(), Place.BRANCH, behind);
                }
                case Display display -> {}
                case Move move -> {}
                case ControlStatement control -> {}
                case Continue nothing -> {}
                case StopRun stop -> {}
            }
        }
    }

    static List<Statement> together(List<Statement> first, List<Statement> second) {
        return Stream.concat(first.stream(), second.stream()).toList();
    }

    /** What runs after the statement, if nothing ends the run. */
    List<Statement> behind(Statement statement) {
        return positions.get(statement).behind();
    }

    /** Whether another statement follows directly. */
    boolean hasNext(Statement statement) {
        return positions.get(statement).hasNext();
    }

    /** Whether the statement stands directly in a SIZE ERROR phrase. */
    boolean isInPhrase(Statement statement) {
        return positions.get(statement).place() == Place.PHRASE;
    }

    /** Whether the statement stands directly in a branch of an IF or EVALUATE. */
    boolean isInBranch(Statement statement) {
        return positions.get(statement).place() == Place.BRANCH;
    }

    /** Whether the run ends in another way if the items hold something else before {@code rest} runs. */
    boolean matters(State actual, State other, List<Statement> rest) {
        return matters(actual, rest, other, rest);
    }

    /** Whether the two ways to go on give another output, exit code or stored bytes. */
    boolean matters(State actual, List<Statement> rest, State other, List<Statement> otherRest) {
        if (rest.equals(otherRest) && actual.holdsTheSameAs(other)) {
            return false;
        }
        return differ(startingWith(actual, rest), startingWith(other, otherRest));
    }

    /** The program that goes on from {@code state}. Text as the VALUE of any item is stored as it stands. */
    private Program startingWith(State state, List<Statement> rest) {
        List<DataItem> items = new ArrayList<>();
        for (DataItem item : program.workingStorage()) {
            AlphanumericLiteral bytes = new AlphanumericLiteral(Bytes.ascii(state.bytes(item.name())));
            items.add(new DataItem(item.name(), item.type(), Optional.of(bytes), item.line()));
        }
        return new Program(program.programId(), items, rest);
    }

    /** Whether two programs do not end in the same way. */
    static boolean differ(Program one, Program other) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ByteArrayOutputStream otherOutput = new ByteArrayOutputStream();
        FinishedRun run = run(one, output);
        FinishedRun otherRun = run(other, otherOutput);
        return run.exitCode() != otherRun.exitCode()
                || !Arrays.equals(run.workingStorage(), otherRun.workingStorage())
                || !Arrays.equals(output.toByteArray(), otherOutput.toByteArray());
    }

    private static FinishedRun run(Program program, ByteArrayOutputStream output) {
        try {
            return Interpreter.observe(program, output, RunObserver.NONE);
        } catch (IOException e) {
            throw new UncheckedIOException("writing to memory failed", e);
        }
    }
}

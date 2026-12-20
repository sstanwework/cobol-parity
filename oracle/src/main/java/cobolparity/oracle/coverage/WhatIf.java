package cobolparity.oracle.coverage;

import cobolparity.engine.Detour;
import cobolparity.engine.FinishedRun;
import cobolparity.engine.Interpreter;
import cobolparity.engine.RunObserver;
import cobolparity.engine.RunStoppedException;
import cobolparity.ir.ArithmeticStatement;
import cobolparity.ir.Branch;
import cobolparity.ir.Choice;
import cobolparity.ir.Continue;
import cobolparity.ir.ControlStatement;
import cobolparity.ir.Display;
import cobolparity.ir.InlinePerform;
import cobolparity.ir.Move;
import cobolparity.ir.Program;
import cobolparity.ir.Statement;
import cobolparity.ir.StopRun;
import cobolparity.oracle.generator.ProgramGenerator;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Finds out whether something changes the end of a run. It takes up the run where it is, with something else in the
 * items or at another step, and compares what comes of it with what came of the run itself.
 *
 * <p>A changed run can go on for ever. One that reaches the limit counts as another end: the harness never takes it for
 * a pass.
 */
final class WhatIf {
    /** Where a statement stands. */
    private enum Place {
        PARAGRAPH,
        PHRASE,
        BRANCH,
        LOOP
    }

    /** @param hasNext whether another statement follows in the same phrase, branch, loop or paragraph */
    private record Position(Place place, boolean hasNext) {}

    private final Program program;
    /** Two statements can be equal, so this is about identity. */
    private final Map<Statement, Position> positions = new IdentityHashMap<>();

    // How the program ends
    private final byte[] output;
    private final FinishedRun end;

    // The run that an observer watches now
    private Interpreter run;
    private Counting written;

    WhatIf(Program program) {
        this.program = program;
        note(program.statements(), Place.PARAGRAPH);
        program.procedures().forEach(procedure -> note(procedure.statements(), Place.PARAGRAPH));
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        try {
            this.end = Interpreter.observe(program, all, RunObserver.NONE, ProgramGenerator.MOST_STEPS);
        } catch (IOException e) {
            throw new UncheckedIOException("writing to memory failed", e);
        }
        this.output = all.toByteArray();
    }

    private void note(List<Statement> body, Place place) {
        for (int i = 0; i < body.size(); i++) {
            positions.put(body.get(i), new Position(place, i + 1 < body.size()));
            switch (body.get(i)) {
                case ArithmeticStatement arithmetic -> {
                    note(arithmetic.phrases().onSizeError(), Place.PHRASE);
                    note(arithmetic.phrases().notOnSizeError(), Place.PHRASE);
                }
                case Choice choice -> {
                    for (Branch branch : choice.branches()) {
                        note(branch.statements(), Place.BRANCH);
                    }
                    note(choice.otherwise(), Place.BRANCH);
                }
                case InlinePerform perform -> note(perform.statements(), Place.LOOP);
                case Display display -> {}
                case Move move -> {}
                case ControlStatement control -> {}
                case Continue nothing -> {}
                case StopRun stop -> {}
            }
        }
    }

    // Where a statement stands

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

    /** The position of the first statement in a phrase or branch, or behind the statement around it if it is empty. */
    int startOf(List<Statement> body, Statement around) {
        return body.isEmpty() ? run.behind(around) : run.startOf(body.getFirst());
    }

    int behind(Statement statement) {
        return run.behind(statement);
    }

    /** The position from which the run goes on. */
    int here() {
        return run.now().position();
    }

    /** The position where the run is over. */
    int atTheEnd() {
        return run.end();
    }

    // What would come of it

    /** Runs the program again. While it runs, the observer can ask the questions below. */
    void watch(RunObserver observer) {
        written = new Counting();
        run = Interpreter.start(program, written, observer, ProgramGenerator.MOST_STEPS);
        try {
            run.finish();
        } catch (IOException e) {
            throw new UncheckedIOException("writing to nowhere failed", e);
        }
    }

    /** Whether the run ends in another way if the items hold something else from here on. */
    boolean matters(State actual, State other) {
        return matters(actual, here(), other, here());
    }

    /**
     * Whether the run ends in another way if it goes on at {@code otherPosition} with {@code other} in its items.
     *
     * @param actual what the items hold when the run gets to {@code position}
     */
    boolean matters(State actual, int position, State other, int otherPosition) {
        if (position == otherPosition && actual.holdsTheSameAs(other)) {
            return false;
        }
        Detour detour = run.now().at(otherPosition).holding(other.bytesOf(program.workingStorage()));
        return endsInAnotherWay(written.count, stdout -> run.goOn(detour, stdout, ProgramGenerator.MOST_STEPS));
    }

    /** Whether another program ends in another way. */
    boolean differsFrom(Program other) {
        return endsInAnotherWay(
                0, stdout -> Interpreter.observe(other, stdout, RunObserver.NONE, ProgramGenerator.MOST_STEPS));
    }

    private interface Way {
        FinishedRun go(OutputStream stdout) throws IOException;
    }

    /** @param from how much of the output is written already */
    private boolean endsInAnotherWay(int from, Way way) {
        Expected expected = new Expected(output, from);
        try {
            FinishedRun other = way.go(expected);
            return expected.position < output.length
                    || other.exitCode() != end.exitCode()
                    || !Arrays.equals(other.workingStorage(), end.workingStorage());
        } catch (Expected.OtherOutput | RunStoppedException e) {
            return true;
        } catch (IOException e) {
            throw new UncheckedIOException("writing to memory failed", e);
        }
    }

    private static final class Counting extends OutputStream {
        private int count;

        @Override
        public void write(int b) {
            count++;
        }

        @Override
        public void write(byte[] bytes, int offset, int length) {
            count += length;
        }
    }

    /** Takes what a program is known to write, and stops the run at the first byte that is not the one. */
    private static final class Expected extends OutputStream {
        private final byte[] output;
        private int position;

        static final class OtherOutput extends IOException {
            private static final long serialVersionUID = 1;
        }

        Expected(byte[] output, int from) {
            this.output = output;
            this.position = from;
        }

        @Override
        public void write(int b) throws OtherOutput {
            if (position == output.length || output[position] != (byte) b) {
                throw new OtherOutput();
            }
            position++;
        }
    }
}

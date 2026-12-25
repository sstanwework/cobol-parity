package cobolparity.oracle.coverage;

import cobolparity.engine.Detour;
import cobolparity.engine.FinishedRun;
import cobolparity.engine.Interpreter;
import cobolparity.engine.RunObserver;
import cobolparity.engine.RunStoppedException;
import cobolparity.engine.WorkingStorage;
import cobolparity.ir.DataItem;
import cobolparity.ir.ProcedureReference;
import cobolparity.ir.Program;
import cobolparity.ir.Statement;
import cobolparity.oracle.generator.ProgramGenerator;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.List;

/**
 * Finds out whether something changes the end of a run. It takes up the run where it is, with something else in the
 * items or at another step, and compares what comes of it with what came of the run itself.
 *
 * <p>A changed run can go on for ever. One that reaches the limit counts as another end: the harness never takes it for
 * a pass.
 */
final class WhatIf {
    private final Program program;
    private final Surroundings surroundings;
    private final Places places;
    /** The items of the program, laid out once. Each state has a copy of its own. */
    private final WorkingStorage layout;

    // How the program ends
    private final byte[] output;
    private final FinishedRun end;

    // The run that an observer watches now
    private Interpreter run;
    private Counting written;

    WhatIf(Program program) {
        this.program = program;
        this.surroundings = new Surroundings(program);
        this.places = new Places(program.workingStorage());
        this.layout = new WorkingStorage(program.workingStorage());
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        try {
            this.end = Interpreter.observe(program, all, RunObserver.NONE, ProgramGenerator.MOST_STEPS);
        } catch (IOException e) {
            throw new UncheckedIOException("writing to memory failed", e);
        }
        this.output = all.toByteArray();
    }

    /** Where references point. */
    Places places() {
        return places;
    }

    /** Where each statement stands. */
    Surroundings surroundings() {
        return surroundings;
    }

    // Positions in the list of steps

    /** The position of the first statement in a phrase or branch, or behind the statement around it if it is empty. */
    int startOf(List<Statement> body, Statement around) {
        return body.isEmpty() ? run.behind(around) : run.startOf(body.getFirst());
    }

    int startOf(Statement statement) {
        return run.startOf(statement);
    }

    int behind(Statement statement) {
        return run.behind(statement);
    }

    /** The position where a paragraph or section starts. */
    int startOf(ProcedureReference procedure) {
        return run.startOf(procedure);
    }

    /** The position where a paragraph or section ends. */
    int endOf(ProcedureReference procedure) {
        return run.endOf(procedure);
    }

    /** The position from which the run goes on. */
    int here() {
        return now().position();
    }

    /** What the items hold here, as a copy. */
    State state() {
        return new State(layout.holding(now().storage()));
    }

    /** The items of the program, laid out. */
    List<DataItem> items() {
        return program.workingStorage();
    }

    /** How the run goes on. */
    Detour now() {
        return run.now();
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
        return endsInAnotherWay(now().at(otherPosition).holding(other.bytes()));
    }

    /** Whether the run ends in another way if it goes on like this from here. */
    boolean matters(Detour other) {
        return matters(other, now());
    }

    /** @param actual how the run does go on from here, if it has not got there yet */
    boolean matters(Detour other, Detour actual) {
        boolean isSame = other.position() == actual.position()
                && other.performs().equals(actual.performs())
                && other.counters().equals(actual.counters())
                && Arrays.equals(other.storage(), actual.storage());
        return !isSame && endsInAnotherWay(other);
    }

    private boolean endsInAnotherWay(Detour detour) {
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

package cobolparity.engine;

import cobolparity.ir.ArithmeticStatement;
import cobolparity.ir.Branch;
import cobolparity.ir.Choice;
import cobolparity.ir.Continue;
import cobolparity.ir.Display;
import cobolparity.ir.Move;
import cobolparity.ir.Program;
import cobolparity.ir.Statement;
import cobolparity.ir.StopRun;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

/**
 * A program as a flat list of steps, in the order of its source. A run can go on from any of them, whatever it has
 * done before. docs/adr/0007-control-flow.md gives the reasons.
 */
final class Steps {
    private final List<Step> steps = new ArrayList<>();

    private Steps() {}

    static Steps of(Program program) {
        Steps steps = new Steps();
        steps.addAll(program.statements());
        return steps;
    }

    Step get(int position) {
        return steps.get(position);
    }

    /** The position behind the last step, where a run ends. */
    int end() {
        return steps.size();
    }

    private void addAll(List<Statement> statements) {
        statements.forEach(this::add);
    }

    private void add(Statement statement) {
        switch (statement) {
            case Display display -> steps.add(new Step.Show(display));
            case Move move -> steps.add(new Step.Copy(move));
            case Continue nothing -> steps.add(new Step.Begin(nothing));
            case StopRun stop -> steps.add(new Step.Stop(stop));
            case ArithmeticStatement arithmetic -> add(arithmetic);
            case Choice choice -> add(choice);
        }
    }

    private void add(ArithmeticStatement statement) {
        int calculation = leaveRoom();
        int onSizeError = end();
        addAll(statement.phrases().onSizeError());
        int behind = leaveRoom();
        int notOnSizeError = end();
        addAll(statement.phrases().notOnSizeError());
        steps.set(calculation, new Step.Calculate(statement, onSizeError, notOnSizeError));
        steps.set(behind, new Step.Jump(end()));
    }

    private void add(Choice choice) {
        steps.add(new Step.Begin(choice));
        List<Integer> ends = new ArrayList<>();
        for (Branch branch : choice.branches()) {
            int test = leaveRoom();
            addAll(branch.statements());
            ends.add(leaveRoom());
            steps.set(test, new Step.Unless(branch.condition(), end()));
        }
        addAll(choice.otherwise());
        fill(ends, Step.Jump::new);
    }

    /** Adds a step that has to know where a later one stands. Returns its position, to be filled afterwards. */
    private int leaveRoom() {
        steps.add(null);
        return end() - 1;
    }

    /** Puts a step that leads to the current end into each of the positions. */
    private void fill(List<Integer> positions, IntFunction<Step> step) {
        for (int position : positions) {
            steps.set(position, step.apply(end()));
        }
    }
}

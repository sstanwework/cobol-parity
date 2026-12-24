package cobolparity.engine;

import cobolparity.ir.ArithmeticStatement;
import cobolparity.ir.Branch;
import cobolparity.ir.Choice;
import cobolparity.ir.Continue;
import cobolparity.ir.ControlStatement;
import cobolparity.ir.Display;
import cobolparity.ir.Exit;
import cobolparity.ir.GoTo;
import cobolparity.ir.GoToDepending;
import cobolparity.ir.Initialize;
import cobolparity.ir.InlinePerform;
import cobolparity.ir.Level;
import cobolparity.ir.Loop;
import cobolparity.ir.Move;
import cobolparity.ir.Once;
import cobolparity.ir.Perform;
import cobolparity.ir.Procedure;
import cobolparity.ir.ProcedureReference;
import cobolparity.ir.Program;
import cobolparity.ir.SizeErrorPhrases;
import cobolparity.ir.Statement;
import cobolparity.ir.StopRun;
import cobolparity.ir.Times;
import cobolparity.ir.Until;
import cobolparity.ir.Varying;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * A program as a flat list of steps, in the order of its source. A run can go on from any of them, whatever it has
 * done before. docs/adr/0007-control-flow.md gives the reasons.
 */
final class Steps {
    private final List<Step> steps = new ArrayList<>();
    private int counters;

    // Where the procedures of the program start and end. An end is the position of an End step.
    private final int[] starts;
    private final int[] ends;
    /** Steps that lead to a procedure. They can only be written when all procedures have their place. */
    private final List<Runnable> whenAllHaveTheirPlace = new ArrayList<>();

    // Positions with room for a jump that leaves what is being written.
    private final List<Integer> paragraphExits = new ArrayList<>();
    private final List<Integer> sectionExits = new ArrayList<>();
    /** The inline PERFORMs around the current statement, the innermost first. */
    private final Deque<LoopExits> loops = new ArrayDeque<>();

    /** Where the steps of each statement are. Two statements can be equal, so this is about identity. */
    private final Map<Statement, Place> places = new IdentityHashMap<>();

    private record Place(int start, int behind) {}

    /** The jumps that EXIT PERFORM and EXIT PERFORM CYCLE need. */
    private record LoopExits(List<Integer> leave, List<Integer> cycle) {}

    private Steps(Program program) {
        List<Procedure> procedures = program.procedures();
        starts = new int[procedures.size()];
        ends = new int[procedures.size()];
        addAll(program.statements());
        jumpHereFrom(paragraphExits);
        int section = -1;
        for (int i = 0; i < procedures.size(); i++) {
            Procedure procedure = procedures.get(i);
            if (procedure.isSection()) {
                endSection(section);
                section = i;
            }
            starts[i] = end();
            addAll(procedure.statements());
            jumpHereFrom(paragraphExits);
            if (!procedure.isSection()) {
                ends[i] = end();
                steps.add(new Step.End());
            }
        }
        endSection(section);
        whenAllHaveTheirPlace.forEach(Runnable::run);
    }

    static Steps of(Program program) {
        return new Steps(program);
    }

    Step get(int position) {
        return steps.get(position);
    }

    /** The position behind the last step, where a run ends. */
    int end() {
        return steps.size();
    }

    /** How many counters the loops need. */
    int counters() {
        return counters;
    }

    /** @param section what ends here. It is negative for the paragraphs in front of the first section */
    private void endSection(int section) {
        jumpHereFrom(sectionExits);
        if (section >= 0) {
            ends[section] = end();
            steps.add(new Step.End());
        }
    }

    private void addAll(List<Statement> statements) {
        statements.forEach(this::add);
    }

    private void add(Statement statement) {
        int start = end();
        addSteps(statement);
        places.put(statement, new Place(start, end()));
    }

    private void addSteps(Statement statement) {
        switch (statement) {
            case Display display -> steps.add(new Step.Show(display));
            case Move move -> steps.add(new Step.Copy(move));
            case Initialize initialize -> steps.add(new Step.Clear(initialize));
            case Continue nothing -> steps.add(new Step.Begin(nothing));
            case StopRun stop -> steps.add(new Step.Stop(stop));
            case ArithmeticStatement arithmetic -> addCalculation(arithmetic);
            case Choice choice -> addChoice(choice);
            case ControlStatement control -> {
                steps.add(new Step.Begin(control));
                addJumps(control);
            }
        }
    }

    private void addCalculation(ArithmeticStatement statement) {
        int calculation = leaveRoom();
        if (statement.phrases().equals(SizeErrorPhrases.NONE)) {
            steps.set(calculation, new Step.Calculate(statement, end(), end()));
            return;
        }
        int onSizeError = end();
        addAll(statement.phrases().onSizeError());
        int behind = leaveRoom();
        int notOnSizeError = end();
        addAll(statement.phrases().notOnSizeError());
        steps.set(calculation, new Step.Calculate(statement, onSizeError, notOnSizeError));
        steps.set(behind, new Step.Jump(end()));
    }

    private void addChoice(Choice choice) {
        steps.add(new Step.Begin(choice));
        List<Integer> ends = new ArrayList<>();
        for (Branch branch : choice.branches()) {
            int test = leaveRoom();
            addAll(branch.statements());
            if (!branch.goesOn()) {
                ends.add(leaveRoom());
            }
            steps.set(test, new Step.Unless(branch.condition(), choice.line(), end()));
        }
        addAll(choice.otherwise());
        jumpHereFrom(ends);
    }

    private void addJumps(ControlStatement statement) {
        switch (statement) {
            case GoTo goTo -> {
                int jump = leaveRoom();
                whenAllHaveTheirPlace.add(() -> steps.set(jump, new Step.Jump(start(goTo.target()))));
            }
            case GoToDepending goTo -> {
                int jump = leaveRoom();
                whenAllHaveTheirPlace.add(() -> steps.set(
                        jump, new Step.Choose(goTo, goTo.targets().stream().map(this::start).toList())));
            }
            case Exit exit -> exits(exit.part()).add(leaveRoom());
            case Perform perform -> addLoop(perform.loop(), perform.line(), () -> {
                int open = leaveRoom();
                whenAllHaveTheirPlace.add(() -> steps.set(
                        open, new Step.Open(perform, start(perform.first()), end(perform.last()))));
            });
            case InlinePerform perform -> {
                LoopExits exits = new LoopExits(new ArrayList<>(), new ArrayList<>());
                loops.push(exits);
                addLoop(perform.loop(), perform.line(), () -> {
                    addAll(perform.statements());
                    jumpHereFrom(exits.cycle());
                });
                jumpHereFrom(exits.leave());
                loops.pop();
            }
        }
    }

    int start(ProcedureReference procedure) {
        return starts[procedure.index()];
    }

    int end(ProcedureReference procedure) {
        return ends[procedure.index()];
    }

    int start(Statement statement) {
        return places.get(statement).start();
    }

    /** The position behind everything that belongs to the statement. */
    int behind(Statement statement) {
        return places.get(statement).behind();
    }

    private List<Integer> exits(Exit.Part part) {
        return switch (part) {
            case PARAGRAPH -> paragraphExits;
            case SECTION -> sectionExits;
            case PERFORM -> loops.element().leave();
            case PERFORM_CYCLE -> loops.element().cycle();
        };
    }

    /**
     * @param line the line of the PERFORM
     * @param pass adds the steps of one pass
     */
    private void addLoop(Loop loop, int line, Runnable pass) {
        switch (loop) {
            case Once once -> pass.run();
            case Times times -> {
                int counter = counters++;
                steps.add(new Step.SetCounter(counter, times));
                int test = leaveRoom();
                pass.run();
                steps.add(new Step.Jump(test));
                steps.set(test, new Step.CountDown(counter, times, end()));
            }
            case Until until when until.testAfter() -> {
                int top = end();
                pass.run();
                steps.add(new Step.Unless(until.condition(), line, top));
            }
            case Until until -> {
                int test = leaveRoom();
                pass.run();
                steps.add(new Step.Jump(test));
                steps.set(test, new Step.When(until.condition(), line, end()));
            }
            case Varying varying -> {
                add(varying.levels().getFirst().start());
                addLevel(varying, 0, line, pass);
            }
        }
    }

    /**
     * Adds the loop of one level of VARYING, with those inside of it. Its item has its start value already. Each pass
     * gives the next item its start value before it tests the condition of this one.
     */
    private void addLevel(Varying varying, int number, int line, Runnable pass) {
        Level level = varying.levels().get(number);
        boolean isInnermost = number == varying.levels().size() - 1;
        int top = end();
        if (!isInnermost) {
            add(varying.levels().get(number + 1).start());
        }
        int test = varying.testAfter() ? -1 : leaveRoom();
        if (isInnermost) {
            pass.run();
        } else {
            addLevel(varying, number + 1, line, pass);
        }
        if (varying.testAfter()) {
            test = leaveRoom();
        }
        add(level.step());
        steps.add(new Step.Jump(top));
        steps.set(test, new Step.When(level.until(), line, end()));
    }

    /** Adds a step that has to know where a later one stands. Returns its position, to be filled afterwards. */
    private int leaveRoom() {
        steps.add(null);
        return end() - 1;
    }

    /** Puts a jump to the current end into each of the positions, and forgets them. */
    private void jumpHereFrom(List<Integer> positions) {
        for (int position : positions) {
            steps.set(position, new Step.Jump(end()));
        }
        positions.clear();
    }
}

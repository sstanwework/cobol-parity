package cobolparity.engine;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cobolparity.ir.AlphanumericLiteral;
import cobolparity.ir.ArithmeticStatement;
import cobolparity.ir.Branch;
import cobolparity.ir.Choice;
import cobolparity.ir.Condition;
import cobolparity.ir.DataItem;
import cobolparity.ir.DataReference;
import cobolparity.ir.Display;
import cobolparity.ir.InlinePerform;
import cobolparity.ir.Level;
import cobolparity.ir.Move;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.NumericType;
import cobolparity.ir.Once;
import cobolparity.ir.Operator;
import cobolparity.ir.Perform;
import cobolparity.ir.Procedure;
import cobolparity.ir.ProcedureReference;
import cobolparity.ir.Program;
import cobolparity.ir.Receiver;
import cobolparity.ir.Relation;
import cobolparity.ir.RelationalOperator;
import cobolparity.ir.Sender;
import cobolparity.ir.SizeErrorPhrases;
import cobolparity.ir.Statement;
import cobolparity.ir.StopRun;
import cobolparity.ir.Times;
import cobolparity.ir.Update;
import cobolparity.ir.Varying;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/** An observer can see how a run goes on from the place where it is, and what would come of it otherwise. */
class DetourTest {
    private static final ProcedureReference COUNT = new ProcedureReference(0);
    private static final DataReference N = new DataReference("N");

    private static NumericLiteral number(int value) {
        return new NumericLiteral(NumericLiteral.Sign.NONE, String.valueOf(value), 0);
    }

    private static Statement show(String text) {
        return new Display(List.of(new AlphanumericLiteral(text), N), false, 1);
    }

    private static final Update STEP = new Update(
            Operator.ADD, number(1), List.of(new Receiver(N, false)), SizeErrorPhrases.NONE, 1);
    private static final Perform AGAIN = new Perform(COUNT, COUNT, Once.ONCE, 1);
    private static final Choice CHOICE = new Choice(
            List.of(new Branch(new Relation(N, RelationalOperator.LESS, number(3)), List.of(AGAIN))), List.of(), 1);
    private static final Perform TWICE = new Perform(COUNT, COUNT, new Times(number(2)), 1);
    private static final Statement BACK = show("b");

    /** A paragraph that performs itself until N is 3, performed twice. */
    private static final Program PROGRAM = new Program(
            "TEST",
            List.of(new DataItem("N", new NumericType(1, 0, false), Optional.empty(), 1)),
            List.of(TWICE, show("m"), new StopRun(1)),
            List.of(new Procedure("COUNT", false, List.of(STEP, CHOICE, BACK), 1)));

    /** Asks a question at every event of a run. Only what the run writes after the event can belong to the answer. */
    private static List<String> atEachEvent(Function<Interpreter, String> question) throws IOException {
        List<String> answers = new ArrayList<>();
        Interpreter[] run = new Interpreter[1];
        RunObserver observer = new RunObserver() {
            private void ask() {
                answers.add(question.apply(run[0]));
            }

            @Override
            public void beforeStatement(Statement statement) {
                ask();
            }

            @Override
            public void beforeTest(Condition condition) {
                ask();
            }

            @Override
            public void counted(Times loop, int counter) {
                ask();
            }

            @Override
            public void beforeTest(Times loop, int counter) {
                ask();
            }

            @Override
            public void opened(OpenPerform perform) {
                assertEquals(perform, run[0].now().performs().getLast());
                ask();
            }

            @Override
            public void atEnd(int position) {
                ask();
            }

            @Override
            public void calculated(ArithmeticStatement statement, boolean sizeError) {
                ask();
            }
        };
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        run[0] = Interpreter.start(PROGRAM, output, observer, 1000);
        FinishedRun end = run[0].finish();
        assertEquals("b3b3b3b4m4", text(output));
        assertArrayEquals(new byte[] {'4'}, end.workingStorage());
        return answers;
    }

    private static String text(ByteArrayOutputStream output) {
        return output.toString(StandardCharsets.ISO_8859_1);
    }

    private static String goOn(Interpreter run, Detour detour) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try {
            FinishedRun end = run.goOn(detour, output, 1000);
            return text(output) + " " + new String(end.workingStorage(), StandardCharsets.ISO_8859_1);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Whatever the event is, the rest of the run is the same as without it. */
    @Test
    void aRunGoesOnFromHere() throws IOException {
        List<String> rests = atEachEvent(run -> goOn(run, run.now()));
        assertEquals("b3b3b3b4m4 4", rests.getFirst());
        assertEquals(" 4", rests.getLast());
        assertTrue(rests.contains("b4m4 4"));
        String before = rests.getFirst();
        for (String rest : rests) {
            assertTrue(before.endsWith(rest), rest + " behind " + before);
            before = rest;
        }
    }

    /** Each time, the first PERFORM is about to run. */
    @Test
    void anotherWay() throws IOException {
        assertEquals("b5b6m6 6", first(run -> goOn(run, run.now().holding(new byte[] {'4'}))));
        assertEquals("m0 0", first(run -> goOn(run, run.now().at(run.behind(TWICE)))));
        assertEquals("b3b3b3 3", first(run -> goOn(run, run.now().at(run.startOf(COUNT)))));
        assertEquals("b0 0", first(run -> goOn(run, run.now().at(run.startOf(BACK)))));
        assertEquals(" 0", first(run -> goOn(run, run.now().at(run.end()))));
        assertEquals(" 0", first(run -> goOn(run, run.now().at(run.endOf(COUNT)))));
        assertEquals("b3b3b3 3", first(run -> goOn(run, run.now().at(run.startOf(STEP)))));
        assertEquals("b0 0", first(run -> goOn(run, run.now().at(run.behind(CHOICE)))));
    }

    private static String first(Function<Interpreter, String> question) throws IOException {
        return atEachEvent(question).getFirst();
    }

    /** With other counters and other open PERFORMs. The paragraph is open three times when N is 3. */
    @Test
    void otherCountersAndOtherOpenPerforms() throws IOException {
        List<String> counters = atEachEvent(run -> goOn(run, run.now().withCounter(0, 3)));
        // The second event comes when the count has been read, and the third one before the first pass.
        assertEquals("b3b3b3b4m4 4", counters.get(0));
        assertEquals("b3b3b3b4b5m5 5", counters.get(1));
        assertEquals("b3b3b3b4b5m5 5", counters.get(2));
        List<String> performs = atEachEvent(run -> {
            List<OpenPerform> open = run.now().performs();
            return open.size() < 3 ? "" : goOn(run, run.now().withPerforms(open.subList(0, 1)));
        });
        assertTrue(performs.contains("b3b4m4 4"), performs.toString());
        List<String> opened = atEachEvent(run -> run.now().performs().stream()
                .map(OpenPerform::statement)
                .toList()
                .equals(List.of(TWICE, AGAIN, AGAIN)) ? "all" : "");
        assertTrue(opened.contains("all"));
    }

    /** The start and the step of VARYING are statements too, although nobody wrote them as one. */
    @Test
    void theStepOfALoop() throws IOException {
        Move start = new Move(number(1), List.of(N), 1);
        Statement loop = new InlinePerform(List.of(show("p")), new Varying(false, List.of(
                new Level(start, STEP, new Relation(N, RelationalOperator.GREATER, number(3))))), 1);
        Program program = new Program("TEST", PROGRAM.workingStorage(), List.of(loop), List.of());
        List<String> answers = new ArrayList<>();
        Interpreter[] run = new Interpreter[1];
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        run[0] = Interpreter.start(program, output, new RunObserver() {
            @Override
            public void afterMove(Sender sender, DataReference receiver) {
                answers.add(goOn(run[0], run[0].now().at(run[0].startOf(start)).holding(new byte[] {'7'})));
                answers.add(goOn(run[0], run[0].now().at(run[0].behind(start)).holding(new byte[] {'3'})));
            }

            @Override
            public void calculated(ArithmeticStatement statement, boolean sizeError) {
                answers.add(goOn(run[0], run[0].now().at(run[0].startOf(STEP))));
                answers.add(goOn(run[0], run[0].now().at(run[0].behind(STEP))));
            }
        }, 1000);
        run[0].finish();
        assertEquals("p1p2p3", text(output));
        assertEquals(List.of("p1p2p3 4", "p3 4", "p3 4", "p2p3 4", " 4", "p3 4", " 5", " 4"), answers);
    }

    @Test
    void theLimitHoldsForTheOtherWay() {
        assertThrows(RunStoppedException.class, () -> atEachEvent(run -> {
            try {
                return String.valueOf(run.goOn(run.now(), new ByteArrayOutputStream(), 3));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }));
    }

    @Test
    void storageOfAnotherSizeIsRefused() {
        assertThrows(
                IllegalArgumentException.class, () -> atEachEvent(run -> goOn(run, run.now().holding(new byte[2]))));
    }
}

package cobolparity.engine;

import static cobolparity.engine.Items.ZERO;
import static cobolparity.engine.Items.at;
import static cobolparity.engine.Items.filler;
import static cobolparity.engine.Items.group;
import static cobolparity.engine.Items.number;
import static cobolparity.engine.Items.part;
import static cobolparity.engine.Items.partToTheEnd;
import static cobolparity.engine.Items.ref;
import static cobolparity.engine.Items.text;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import cobolparity.ir.AlphanumericLiteral;
import cobolparity.ir.Compute;
import cobolparity.ir.Condition;
import cobolparity.ir.DataItem;
import cobolparity.ir.DataReference;
import cobolparity.ir.Display;
import cobolparity.ir.DivideWithRemainder;
import cobolparity.ir.Expression;
import cobolparity.ir.FigurativeConstant;
import cobolparity.ir.Initialize;
import cobolparity.ir.InlinePerform;
import cobolparity.ir.Move;
import cobolparity.ir.NumericLiteral;
import cobolparity.ir.Operand;
import cobolparity.ir.Operation;
import cobolparity.ir.Operator;
import cobolparity.ir.Program;
import cobolparity.ir.Receiver;
import cobolparity.ir.Relation;
import cobolparity.ir.RelationalOperator;
import cobolparity.ir.Sender;
import cobolparity.ir.SizeErrorPhrases;
import cobolparity.ir.Statement;
import cobolparity.ir.Until;
import cobolparity.ir.Update;
import cobolparity.runtime.Field;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Groups, tables, redefinitions, references and INITIALIZE. Where a run ends, every expected value is GnuCOBOL's, from
 * a probe program that does the same. Where it stops, the stop is ours: ADR-0008 says when.
 */
class RecordsTest {

    private static String run(List<DataItem> items, Statement... statements) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Interpreter.run(new Program("TEST", items, List.of(statements)), out);
        return out.toString(StandardCharsets.ISO_8859_1);
    }

    private static RunStoppedException stop(List<DataItem> items, Statement... statements) {
        return assertThrows(RunStoppedException.class, () -> run(items, statements));
    }

    /** DISPLAY of items and texts, each item between brackets. */
    private static Display show(Operand... operands) {
        List<Operand> all = new ArrayList<>();
        for (Operand operand : operands) {
            if (operand instanceof DataReference) {
                all.add(new AlphanumericLiteral("["));
                all.add(operand);
                all.add(new AlphanumericLiteral("]"));
            } else {
                all.add(operand);
            }
        }
        return new Display(all, true, 1);
    }

    private static Move move(Sender sender, DataReference... receivers) {
        return new Move(sender, List.of(receivers), 1);
    }

    private static AlphanumericLiteral quoted(String value) {
        return new AlphanumericLiteral(value);
    }

    private static NumericLiteral whole(int value) {
        return new NumericLiteral(NumericLiteral.Sign.NONE, Integer.toString(value), 0);
    }

    private static List<Receiver> receivers(DataReference... items) {
        return Stream.of(items).map(item -> new Receiver(item, false)).toList();
    }

    // Start values

    @Test
    void eachRecordStartsLikeGnuCobols() throws IOException {
        List<DataItem> items = Items.records(
                group(1, "G1", text(5, "A", 2), number(5, "N", 3), filler(5, 2), number(5, DataItem.FILLER, 2),
                        number(5, "S", 3, 1, true)),
                group(1, "G3", text(5, "A", 2), number(5, "N", 3)).value("AB"),
                group(1, "G4", text(5, "A", 2), number(5, "N", 3)).value(ZERO),
                group(1, "G5", text(5, "A", 2), number(5, "N", 3)).value(FigurativeConstant.SPACE),
                group(1, "G6",
                        group(5, "T", Items.text(10, "TA", 1).value("Q"), number(10, "TN", 1).value(whole(7)))
                                .occurs(3),
                        filler(5, 3).value("END")),
                group(1, "G7", group(5, "H", Items.text(10, "HA", 1)), number(5, "HN", 2).value(whole(42))),
                group(1, "G8", Items.text(5, "T8", 1).occurs(3)).value("XYZ"),
                Items.text(1, "R1", 2).value("12"),
                Items.text(1, "R2", 5).redefining(),
                number(1, "R3", 2),
                Items.text(1, "R4", 4).redefining(),
                group(1, "R5", Items.text(5, "R5A", 2).value("AB")),
                group(1, "R6", Items.text(5, "R6A", 3), Items.text(5, "R6B", 2)).redefining());
        assertEquals(
                "[  000  00000][AB   ][00000][     ][Q7Q7Q7END][ 42][XYZ][12\0\0\0][00\0\0][AB\0\0\0]\n",
                run(items, show(ref("G1"), ref("G3"), ref("G4"), ref("G5"), ref("G6"), ref("G7"), ref("G8"),
                        ref("R2"), ref("R4"), ref("R6"))));
    }

    @Test
    void whatARunLeavesBehindIsTheRecordsOneAfterTheOther() throws IOException {
        Program program = new Program("TEST", Items.records(
                Items.text(1, "A", 2).value("AB"),
                Items.text(1, "B", 3).redefining(),
                group(1, "G", number(5, "N", 2).value(whole(7)), Items.text(5, "X", 1))), List.of());
        FinishedRun run = Interpreter.observe(program, new ByteArrayOutputStream(), RunObserver.NONE);
        assertEquals("AB\0" + "07 ", new String(run.workingStorage(), StandardCharsets.ISO_8859_1));
    }

    @Test
    void anObserverSeesEachRecordOnce() throws IOException {
        Program program = new Program("TEST", Items.records(
                Items.text(1, "A", 2).value("AB"),
                Items.text(1, "B", 3).redefining(),
                number(1, "N", 2),
                group(1, "G", Items.text(5, "X", 1))), List.of());
        List<String> seen = new ArrayList<>();
        Interpreter.observe(program, new ByteArrayOutputStream(), new RunObserver() {
            @Override
            public void started(DataItem item, Field field) {
                seen.add(item.name() + " " + field.type() + " "
                        + new String(field.bytes(), StandardCharsets.ISO_8859_1));
            }
        });
        assertEquals(
                List.of("A GroupType[length=3] AB\0", "N NumericType[digits=2, scale=0, signed=false] 00",
                        "G GroupType[length=1]  "),
                seen);
    }

    // References

    /** 01 TB VALUE "3A2B1C". 05 TE OCCURS 3. 10 TK PIC 9. 10 TX PIC X. 01 I PIC 9 VALUE 2. */
    private static final List<DataItem> TABLE = Items.records(
            group(1, "TB", group(5, "TE", number(10, "TK", 1), Items.text(10, "TX", 1)).occurs(3)).value("3A2B1C"),
            number(1, "I", 1).value(whole(2)));

    private static DataReference tk(cobolparity.ir.Index index) {
        return ref("TK OF TE OF TB", index);
    }

    private static DataReference tx(cobolparity.ir.Index index) {
        return ref("TX OF TE OF TB", index);
    }

    private static DataReference te(cobolparity.ir.Index index) {
        return ref("TE OF TB", index);
    }

    private static final DataReference I = ref("I");

    @Test
    void everyFormOfSubscriptFindsItsElement() throws IOException {
        assertEquals(
                "[2][B][1C][3][A][A2B][B]\n",
                run(TABLE, show(
                        tk(at(2)), tx(at(I)), te(at(I, 1)), tk(at(I, -1)), tx(at(tk(at(3)))),
                        part(ref("TB"), at(2), at(3)), part(te(at(I)), at(2), at(1)))));
    }

    /** 01 R VALUE "ABCDEFGHIJKLMNOPQRST": 05 H PIC X(10), 05 C PIC X OCCURS 10. 01 K: 05 E PIC 99 OCCURS 2. */
    @Test
    void anElementOnItsOwnIsReadAsIfItHadASign() throws IOException {
        List<DataItem> items = Items.records(
                group(1, "R", Items.text(5, "H", 10), Items.text(5, "C", 1).occurs(10)).value("ABCDEFGHIJKLMNOPQRST"),
                group(1, "K", number(5, "E", 2).occurs(2)));
        DataReference first = ref("E OF K", at(1));
        // "1)" is 10, and the element becomes "10". "0r" is -2. With each byte as its distance from 0, as a plain item
        // is read, they would be 3 and 66. "1:" is 10 as a start, and becomes "10" too.
        assertEquals(
                "[T][H][J][100r]\n[J][100r]\n",
                run(items,
                        move(quoted("1)0r"), ref("K")),
                        show(ref("C OF R", at(first)), ref("C OF R", at(ref("E OF K", at(2)))),
                                part(ref("R"), at(first), at(1)), ref("K")),
                        move(quoted("1:"), part(ref("K"), at(1), at(2))),
                        show(part(ref("R"), at(first), at(1)), ref("K"))));
    }

    @Test
    void insideTheRecordGnuCobolsArithmeticHolds() throws IOException {
        List<DataItem> items = Items.records(
                group(1, "R", group(5, "A", Items.text(10, "C", 1).occurs(3)).occurs(2)).value("ABCDEF"),
                group(1, "S", Items.text(5, "H", 1).value("H"), Items.text(5, "T", 1).occurs(3).value("T")),
                group(1, "U", Items.text(5, "X", 6).value("ABCDEF"), Items.text(5, "Y", 2).value("GH")));
        assertEquals(
                "[D][H][EFG][DEF]\n",
                run(items, show(
                        ref("C OF A OF R", at(1), at(4)), ref("T OF S", at(0)), part(ref("X OF U"), at(5), at(3)),
                        partToTheEnd(ref("R"), at(4)))));
    }

    /**
     * Subscripts are read from the last to the first, and a start after them. S and U share a byte that holds "A". Read
     * as the signed S, the byte becomes "0", and U then reads 0. Read first, U counts "A" as 17.
     */
    @Test
    void subscriptsAreReadFromTheLastToTheFirstAndAStartAfterThem() throws IOException {
        List<DataItem> items = Items.records(
                group(1, "R", Items.text(5, "F", 40), group(5, "ROW", Items.text(10, "CELL", 1).occurs(20)).occurs(20)),
                group(1, "P", Items.text(5, "G", 10), Items.text(5, "T", 2).occurs(20)),
                group(1, "K", number(5, "S", 1, 0, true), number(5, "U", 1).redefining(),
                        Items.text(5, "X", 1).redefining()));
        DataReference s = ref("S OF K");
        DataReference u = ref("U OF K");
        Move a = move(quoted("A"), ref("X OF K"));
        assertEquals(
                "[P][0]\n[ ][0]\n[M][0]\n",
                run(items,
                        move(FigurativeConstant.SPACE, ref("R"), ref("P")),
                        move(quoted("P"), part(ref("R"), at(20), at(1))),
                        move(quoted("Q"), part(ref("R"), at(360), at(1))),
                        move(quoted("M"), part(ref("P"), at(42), at(1))),
                        move(quoted("N"), part(ref("P"), at(8), at(1))),
                        a, show(ref("CELL OF ROW OF R", at(u), at(s)), ref("X OF K")),
                        a, show(ref("CELL OF ROW OF R", at(s), at(u)), ref("X OF K")),
                        a, show(part(ref("T OF P", at(u)), at(s), at(1)), ref("X OF K"))));
    }

    @Test
    void aReferenceOfLengthZeroTouchesNothingWhereverItStarts() throws IOException {
        List<DataItem> items = Items.records(
                Items.text(1, "X", 5).value("ABCDE"),
                number(1, "N", 5).value(whole(12345)),
                number(1, "L", 1),
                number(1, "K", 4).value(whole(9999)));
        DataReference empty = part(ref("X"), at(ref("K")), at(ref("L")));
        assertEquals(
                "[]\n[ABCDE]\n[     ][00000]\n[]\n",
                run(items,
                        show(empty), move(quoted("Z"), empty), show(ref("X")),
                        move(part(ref("X"), at(2), at(ref("L"))), ref("X")),
                        move(part(ref("X"), at(1), at(ref("L"))), ref("N")),
                        show(ref("X"), ref("N")), show(partToTheEnd(ref("X"), at(6)))));
    }

    /** 01 R: 05 B PIC X, 05 N PIC 9, 05 G with 10 GX PIC X, 05 Z PIC X(3). 01 S PIC 9 VALUE 1. 01 L PIC 9. */
    @Test
    void aLiteralTakesAByteOfAnItemOfOneByteWhateverTheLength() throws IOException {
        List<DataItem> items = Items.records(
                group(1, "R", Items.text(5, "B", 1), number(5, "N", 1), group(5, "G", Items.text(10, "GX", 1)),
                        Items.text(5, "Z", 3)),
                number(1, "S", 1).value(whole(1)),
                number(1, "L", 1));
        Move fill = move(quoted("abcdef"), ref("R"));
        DataReference b = part(ref("B OF R"), at(ref("S")), at(ref("L")));
        // A literal that is not blank takes the byte at the start, also outside its item and with nothing left behind
        // the start. An item of more than one byte takes nothing, and SPACE, ZERO, a blank literal and an item put
        // nothing anywhere.
        assertEquals(
                "[2bcdef]\n[1bcdef]\n[a5cdef]\n[ab5def]\n[a5cdef]\n[5b5def]\n[abcdef]\n",
                run(items,
                        fill, move(quoted("23"), b), show(ref("R")),
                        fill, move(whole(12), b), show(ref("R")),
                        fill, move(whole(5), part(ref("N OF R"), at(ref("S")), at(ref("L")))), show(ref("R")),
                        fill, move(quoted("5"), part(ref("B OF R"), at(ref("S"), 2), at(ref("L")))), show(ref("R")),
                        fill, move(quoted("5"), partToTheEnd(ref("B OF R"), at(ref("S"), 1))), show(ref("R")),
                        fill, move(quoted("5"), b, part(ref("Z OF R"), at(ref("S")), at(ref("L"))),
                                part(ref("GX OF G OF R"), at(ref("S")), at(ref("L")))), show(ref("R")),
                        fill, move(FigurativeConstant.SPACE, b), move(ZERO, b), move(quoted(" "), b),
                        move(ref("Z OF R"), b), show(ref("R"))));
    }

    @Test
    void aReferenceOutsideItsRecordStopsTheRun() {
        List<DataItem> items = Items.records(
                group(1, "R", number(5, "T", 1).occurs(4)), number(1, "K", 1), number(1, "J", 9));
        Display beyond = new Display(List.of(ref("T OF R", at(ref("K")))), true, 7);
        assertEquals(
                "stopped at line 7, because T OF R(K) takes bytes 0 to 0 of a record of 4, and GnuCOBOL's result"
                        + " depends on memory it does not own",
                stop(items, beyond).getMessage());
        assertEquals(
                "stopped at line 7, because T OF R(K) takes bytes 5 to 5 of a record of 4, and GnuCOBOL's result"
                        + " depends on memory it does not own",
                stop(items, move(whole(5), ref("K")), beyond).getMessage());
        assertEquals(
                "stopped at line 7, because R(2:K + 1) takes bytes 2 to 5 of a record of 4, and GnuCOBOL's result"
                        + " depends on memory it does not own",
                stop(items, move(whole(3), ref("K")),
                        new Display(List.of(part(ref("R"), at(2), at(ref("K"), 1))), true, 7)).getMessage());
    }

    @Test
    void aPartOfThePlaceThatDoesNotFitIn32BitsStopsTheRun() {
        // 8 times (268435457 - 1) is 2 to the 31st, and -2147483647 - 1 takes it back to the first byte. GnuCOBOL's
        // products of 32 bits overflow on the way.
        List<DataItem> wide = Items.records(
                group(1, "W", group(5, "E", Items.text(10, "C", 1).occurs(8)).occurs(2)),
                number(1, "J", 9).value(whole(268435457)),
                number(1, "K", 10, 0, true).value(new NumericLiteral(NumericLiteral.Sign.MINUS, "2147483647", 0)));
        assertEquals(
                "stopped at line 7, because C OF E OF W(J K) lies further from its record than GnuCOBOL can count in"
                        + " 32 bits",
                stop(wide, new Display(List.of(ref("C OF E OF W", at(ref("J")), at(ref("K")))), true, 7))
                        .getMessage());
    }

    @Test
    void aNegativeLengthStopsTheRun() {
        List<DataItem> items = Items.records(Items.text(1, "X", 5), number(1, "L", 1).value(whole(1)));
        assertEquals(
                "stopped at line 4, because X(1:L - 2) has the length -1, and GnuCOBOL reads memory it does not own"
                        + " with that",
                stop(items, new Display(List.of(part(ref("X"), at(1), at(ref("L"), -2))), true, 4)).getMessage());
        assertEquals(
                "stopped at line 4, because X(L:) has the length -2, and GnuCOBOL reads memory it does not own with"
                        + " that",
                stop(items, move(whole(8), ref("L")),
                        new Display(List.of(partToTheEnd(ref("X"), at(ref("L")))), true, 4)).getMessage());
    }

    /**
     * GnuCOBOL makes a literal as long as the receiver's item and moves the length of the part from it: past the item,
     * it moves whatever follows the literal in its memory. A part no longer than its item, wherever it starts, and an
     * item as the sender move as usual.
     */
    @Test
    void aLiteralMovedIntoAPartLongerThanItsItemStopsTheRun() throws IOException {
        List<DataItem> items = Items.records(
                group(1, "G", Items.text(5, "Y", 4).value("EFGH"), Items.text(5, "X", 4).value("ABCD"),
                        Items.text(5, "Z", 2)),
                Items.text(1, "W", 6).value("PQRSTU"),
                number(1, "S", 1, 0, true),
                number(1, "L", 1).value(whole(5)));
        assertEquals(
                "[EFG1PQRST ]\n",
                run(items,
                        move(quoted("12"), part(ref("X OF G"), at(ref("S")), at(2))),
                        move(ref("W"), part(ref("X OF G"), at(1), at(ref("L")))),
                        show(ref("G"))));
        assertEquals(
                "stopped at line 6, because X OF G(1:L) is 5 bytes long, more than its item of 4, and GnuCOBOL takes"
                        + " the bytes of a literal beyond that from memory it does not own",
                stop(items, new Move(quoted("Z"), List.of(part(ref("X OF G"), at(1), at(ref("L")))), 6)).getMessage());
        assertEquals(
                "stopped at line 6, because X OF G(S:) is 5 bytes long, more than its item of 4, and GnuCOBOL takes"
                        + " the bytes of a literal beyond that from memory it does not own",
                stop(items, new Move(whole(7), List.of(partToTheEnd(ref("X OF G"), at(ref("S")))), 6)).getMessage());
    }

    @Test
    void aConditionStopsWithTheLineOfItsStatement() {
        List<DataItem> items = Items.records(group(1, "R", Items.text(5, "T", 1).occurs(3)), number(1, "K", 1));
        Condition found = new Relation(ref("T OF R", at(ref("K"))), RelationalOperator.EQUAL, quoted("X"));
        Statement next = new Update(Operator.ADD, whole(1), receivers(ref("K")), SizeErrorPhrases.NONE, 6);
        Statement loop = new InlinePerform(List.of(next), new Until(false, found), 5);
        assertEquals(
                "stopped at line 5, because T OF R(K) takes bytes 0 to 0 of a record of 3, and GnuCOBOL's result"
                        + " depends on memory it does not own",
                stop(items, loop).getMessage());
        assertEquals(
                "stopped at line 5, because T OF R(K) takes bytes 4 to 4 of a record of 3, and GnuCOBOL's result"
                        + " depends on memory it does not own",
                stop(items, move(whole(1), ref("K")), loop).getMessage());
    }

    @Test
    void zeroBesideAPartOfVariableLengthTakesItsLength() throws IOException {
        List<DataItem> items = Items.records(Items.text(1, "X", 5).value("000AB"), number(1, "L", 1));
        DataReference first = part(ref("X"), at(1), at(ref("L")));
        Relation isZero = new Relation(first, RelationalOperator.EQUAL, FigurativeConstant.ZERO);
        Relation zeroIs = new Relation(FigurativeConstant.ZERO, RelationalOperator.EQUAL, first);
        List<Statement> statements = new ArrayList<>();
        for (int length : new int[] {0, 3, 4}) {
            statements.add(move(whole(length), ref("L")));
            statements.add(new cobolparity.ir.Choice(
                    List.of(new cobolparity.ir.Branch(isZero, List.of(show(quoted("Y"))), false)),
                    List.of(show(quoted("N"))), 1));
            statements.add(new cobolparity.ir.Choice(
                    List.of(new cobolparity.ir.Branch(zeroIs, List.of(show(quoted("Y"))), false)),
                    List.of(show(quoted("N"))), 1));
        }
        assertEquals("Y\nY\nY\nY\nN\nN\n", run(items, statements.toArray(Statement[]::new)));
    }

    // When places are found

    /** 01 R. 05 T PIC 9 OCCURS 5. 01 I PIC 9. */
    private static final List<DataItem> DIGITS =
            Items.records(group(1, "R", number(5, "T", 1).occurs(5)), number(1, "I", 1));

    private static DataReference t(cobolparity.ir.Index index) {
        return ref("T OF R", index);
    }

    /** Runs the statement with R holding {@code digits} and I holding 1, and shows both. */
    private static String afterwards(String digits, Statement statement) throws IOException {
        return run(DIGITS, move(quoted(digits), ref("R")), move(whole(1), I), statement,
                new Display(List.of(ref("R"), quoted(" "), I), true, 1));
    }

    private static Expression sum(Expression left, Expression right) {
        return new Operation(Operator.ADD, left, right);
    }

    @Test
    void aMoveFindsItsSenderOnceAndEachReceiverAfterTheOnesInFront() throws IOException {
        assertEquals("31320 3\n", afterwards("31020", move(t(at(I)), I, t(at(I)))));
        assertEquals(
                "3A2B13 3\n",
                run(TABLE, move(whole(1), I), move(tk(at(I)), I, tx(at(I))), new Display(
                        List.of(ref("TB"), quoted(" "), I), true, 1)));
        List<DataItem> five = Items.records(Items.text(1, "R", 5).value("12345"), number(1, "I", 1).value(whole(2)));
        assertEquals(
                "[12323]\n",
                run(five, move(part(ref("R"), at(I), at(2)), part(ref("R"), at(4), at(2)), part(ref("R"), at(I), at(1))),
                        show(ref("R"))));
    }

    @Test
    void aSingleOperandIsFoundAgainForEachReceiver() throws IOException {
        assertEquals("31040 4\n", afterwards("31020",
                new Update(Operator.ADD, t(at(I)), receivers(I, t(at(I))), SizeErrorPhrases.NONE, 1)));
        assertEquals("30020 2\n", afterwards("31020",
                new Update(Operator.SUBTRACT, t(at(I)), receivers(I, t(at(I))), SizeErrorPhrases.NONE, 1)));
        assertEquals("32440 3\n", afterwards("32240",
                new Update(Operator.MULTIPLY, t(at(I)), receivers(I, t(at(I))), SizeErrorPhrases.NONE, 1)));
    }

    @Test
    void aResultOfSeveralOperandsIsWorkedOutOnce() throws IOException {
        assertEquals("31024 5\n", afterwards("31020", new Update(
                Operator.ADD, sum(t(at(I)), t(at(2))), receivers(I, t(at(I))), SizeErrorPhrases.NONE, 1)));
        assertEquals("31040 4\n", afterwards("31020",
                new Compute(sum(t(at(I)), whole(1)), receivers(I, t(at(I))), SizeErrorPhrases.NONE, 1)));
        assertEquals("31040 4\n", afterwards("31020",
                new Compute(sum(I, t(at(I))), receivers(I, t(at(I))), SizeErrorPhrases.NONE, 1)));
    }

    /**
     * 01 TG: 05 T PIC XX OCCURS 3. 01 B PIC X(6). 01 SG: 05 S PIC S99 OCCURS 2. 01 A PIC S999. 01 N PIC 9(4). 01 X PIC X.
     * 01 XR REDEFINES X: 05 XE PIC 9 OCCURS 3. 01 FG: 05 F PIC 9, 05 G PIC 9.
     */
    @Test
    void aSenderWithSubscriptsOrAPartIsCopiedOnceForSeveralReceivers() throws IOException {
        List<DataItem> items = Items.records(
                group(1, "TG", Items.text(5, "T", 2).occurs(3)),
                Items.text(1, "B", 6),
                group(1, "SG", number(5, "S", 2, 0, true).occurs(2)),
                number(1, "A", 3, 0, true),
                number(1, "N", 4),
                Items.text(1, "X", 1),
                group(1, "XR", number(5, "XE", 1).occurs(3)).redefining(),
                group(1, "FG", number(5, "F", 1), number(5, "G", 1)));
        DataReference s1 = ref("S OF SG", at(1));
        // B gets BB, not what T(2) holds after TG(2:3) has been stored. Repairing the sign of S(1) leaves it as it is,
        // unless S(1) is moved to one receiver. XE(2) holds a binary zero: its copy arrives as 0 even in an item of the
        // same picture, which gets the byte itself from XE(3).
        assertEquals(
                "[ABB CC][BB    ]\n[1:2:][+010][0010]\n[102:][+010]\n[00]\n[\u00000]\n",
                run(items,
                        move(quoted("AABBCC"), ref("TG")),
                        move(ref("T OF TG", at(2)), part(ref("TG"), at(2), at(3)), ref("B")),
                        show(ref("TG"), ref("B")),
                        move(quoted("1:2:"), ref("SG")),
                        move(s1, ref("A"), ref("N")),
                        show(ref("SG"), ref("A"), ref("N")),
                        move(quoted("1:2:"), ref("SG")),
                        move(s1, ref("A")),
                        show(ref("SG"), ref("A")),
                        move(ref("XE OF XR", at(2)), ref("F OF FG"), ref("G OF FG")),
                        show(ref("FG")),
                        move(ref("XE OF XR", at(3)), ref("F OF FG")),
                        show(ref("FG"))));
    }

    @Test
    void theRemainderIsFoundAfterTheQuotientIsStored() throws IOException {
        assertEquals("31020 2\n", afterwards("35020", new DivideWithRemainder(
                whole(7), t(at(I)), new Receiver(I, false), t(at(I)), SizeErrorPhrases.NONE, 1)));
    }

    // Moves that overlap

    /** 01 G VALUE "12345678". 05 G0 PIC X. 05 N4 PIC 9(4). 05 G5 PIC X(3). 01 G2 REDEFINES G. 05 M5 PIC 9(5). */
    private static final List<DataItem> OVERLAPPING = Items.records(
            group(1, "G", Items.text(5, "G0", 1), number(5, "N4", 4), Items.text(5, "G5", 3)).value("12345678"),
            group(1, "G2", number(5, "M5", 5), filler(5, 3)).redefining(),
            group(1, "T", number(5, "TN", 3, 0, true).occurs(3)).value("-01-02-03"),
            number(1, "I", 1).value(whole(2)),
            number(1, "J", 1).value(whole(2)));

    @Test
    void aMoveThatOverlapsWithANumberStopsTheRun() {
        assertEquals(
                "stopped at line 3, because N4 OF G and M5 OF G2 share bytes, and GnuCOBOL's result depends on the"
                        + " order in which it moves a number",
                stop(OVERLAPPING, new Move(ref("N4 OF G"), List.of(ref("M5 OF G2")), 3)).getMessage());
        // T(2:4) takes bytes 2 to 5, and TN(2) bytes 4 to 6.
        assertEquals(
                "stopped at line 3, because T(I:4) and TN OF T(J) share bytes, and GnuCOBOL's result depends on the"
                        + " order in which it moves a number",
                stop(OVERLAPPING, new Move(
                        part(ref("T"), at(ref("I")), at(4)), List.of(ref("TN OF T", at(ref("J")))), 3))
                        .getMessage());
    }

    @Test
    void anItemMovedToItselfKeepsItsBytesAndTextThatOverlapsIsCopiedFirst() throws IOException {
        assertEquals(
                "[12345678][-01-02-03]\n[11234578]\n",
                run(OVERLAPPING,
                        move(ref("M5 OF G2"), ref("M5 OF G2")),
                        move(ref("TN OF T", at(ref("I"))), ref("TN OF T", at(ref("J")))),
                        show(ref("G"), ref("T")),
                        move(part(ref("G"), at(1), at(5)), part(ref("G"), at(2), at(5))),
                        show(ref("G"))));
    }

    // INITIALIZE

    /** The record of the probe: 01 G with A, N, FILLER, F7, R REDEFINES F7, T OCCURS 2, H with HB REDEFINES HA. */
    private static final List<DataItem> TO_CLEAR = Items.records(
            group(1, "G",
                    Items.text(5, "A", 2).value("AB"),
                    number(5, "N", 3, 1, true).value(new NumericLiteral(NumericLiteral.Sign.MINUS, "15", 1)),
                    filler(5, 2).value("FF"),
                    number(5, "F7", 1).value(whole(7)),
                    Items.text(5, "R", 1).redefining(),
                    group(5, "T", Items.text(10, "TA", 1).value("Q"), number(10, "TN", 1).value(whole(5))).occurs(2),
                    group(5, "H", Items.text(10, "HA", 1).value("H"), number(10, "HB", 1).redefining())),
            group(1, "GR", number(5, "GRA", 3)).redefining(),
            Items.text(1, "X", 3).value("XYZ"),
            number(1, "Y", 3).value(whole(123)),
            number(1, "I", 1).value(whole(2)),
            Items.text(1, "L", 2).value("LL"),
            Items.text(1, "LR", 4).redefining());

    private static Initialize initialize(DataReference... items) {
        return new Initialize(List.of(items), 1);
    }

    private static final Move STARS = move(quoted("*************"), ref("G"));

    @Test
    void initializeClearsWhatGnuCobolClears() throws IOException {
        assertEquals(
                "[AB01uFF7Q5Q5H]\n[  000FF0 0 0 ]\n[********** 0*][   ][000]\n[000**********]\n[************ ]\n"
                        + "[************0]\n[  *******0***]\n[    ]\n[******** 0***][0]\n",
                run(TO_CLEAR,
                        show(ref("G")), initialize(ref("G")), show(ref("G")),
                        STARS, initialize(ref("T OF G", at(ref("I"))), ref("X"), ref("Y")),
                        show(ref("G"), ref("X"), ref("Y")),
                        STARS, initialize(ref("GR")), show(ref("G")),
                        STARS, initialize(ref("H OF G")), show(ref("G")),
                        STARS, initialize(ref("HB OF H OF G")), show(ref("G")),
                        STARS, initialize(ref("TN OF T OF G", at(1)), ref("A OF G")), show(ref("G")),
                        initialize(ref("LR")), show(ref("LR")),
                        move(whole(0), ref("I")), STARS, initialize(ref("I"), ref("T OF G", at(ref("I"), 1))),
                        show(ref("G"), ref("I"))));
    }

    /**
     * 01 A: 05 B OCCURS 4, 10 C PIC X, 10 FILLER PIC 9. 01 G: 05 H OCCURS 2, 10 I PIC X, 10 J OCCURS 2, 15 FILLER PIC
     * X, 10 FILLER PIC X.
     */
    @Test
    void initializeCopiesTheFirstOccurrenceOfATableOverTheOthers() throws IOException {
        List<DataItem> items = Items.records(
                group(1, "A", group(5, "B", Items.text(10, "C", 1), Items.filler(10, 1)).occurs(4)),
                group(1, "G", group(5, "H",
                        Items.text(10, "I", 1), group(10, "J", Items.filler(15, 1)).occurs(2), Items.filler(10, 1))
                        .occurs(2)));
        // The FILLER items of B keep the byte of the first occurrence. J has nothing to set, so it is not copied.
        assertEquals(
                "[ 1 1 1 1]\n[ bcd bcd]\n[a1b2 3d4]\n",
                run(items,
                        move(quoted("a1b2c3d4"), ref("A")), initialize(ref("A")), show(ref("A")),
                        move(quoted("abcdefgh"), ref("G")), initialize(ref("G")), show(ref("G")),
                        move(quoted("a1b2c3d4"), ref("A")), initialize(ref("B OF A", at(3))), show(ref("A"))));
    }

    @Test
    void initializeFillsAPartWithSpacesEvenInANumber() throws IOException {
        List<DataItem> items = Items.records(number(1, "N", 3).value(whole(123)));
        assertEquals("[1 3]\n", run(items, initialize(part(ref("N"), at(2), at(1))), show(ref("N"))));
    }
}

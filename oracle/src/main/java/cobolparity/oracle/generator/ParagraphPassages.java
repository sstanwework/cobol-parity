package cobolparity.oracle.generator;

import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Passages of whole paragraphs, where a PERFORM and the jumps around it do not fit together. Each one starts with a
 * header. Jumps back are behind a counter that nothing sets back, so that they end however often the run gets there.
 */
final class ParagraphPassages extends PassageWriter {
    /** Hands out the names of paragraphs, and items that only a passage itself changes. */
    interface Names {
        String paragraph();

        /** A name that the given one can qualify. */
        String paragraphLike(String section);

        /** An item with a zero in it, or nothing if the program has no room for it. */
        Optional<String> counter();
    }

    private final Names names;

    ParagraphPassages(Choices choices, NumberChoices literals, Stock stock, Names names) {
        super(choices, literals, stock);
        this.names = names;
    }

    @Override
    List<Supplier<String>> families() {
        return List.of(
                this::recursion, this::recursion, this::oneInsideTheOther, this::jumpOutAndBack,
                this::jumpPastTheEnd, this::exitPastTheEnd, this::sections, this::sameNames,
                this::sameNames, this::choices, this::choices, this::endInFront, this::endInFront);
    }

    private String counter() {
        return names.counter().orElseThrow(NoRoom::new);
    }

    private String show() {
        return "DISPLAY " + letter() + ".";
    }

    /** A paragraph that performs itself, with a loop whose counter all its runs share. */
    private String recursion() {
        String first = names.paragraph();
        String again = names.paragraph();
        String behind = names.paragraph();
        String runs = counter();
        return lines(
                first + ". PERFORM", again + ". DISPLAY", runs + ".",
                again + ". ADD 1 TO", runs + ".",
                "IF", runs, "<", choices.between(3, 4) + "",
                "PERFORM", again, oneOf("", "2 TIMES", "2 TIMES", "2 TIMES", "3 TIMES"), maybe("DISPLAY " + runs),
                "END-IF.",
                behind + ". EXIT.", show());
    }

    /** The inner range goes on past the end of the outer one. */
    private String oneInsideTheOther() {
        String first = names.paragraph();
        String outer = names.paragraph();
        String both = names.paragraph();
        String inner = names.paragraph();
        String behind = names.paragraph();
        return lines(
                first + ". PERFORM", outer, oneOf("THRU ", "THROUGH ") + both + ".", show(), "GO TO", behind + ".",
                outer + ". PERFORM", both, "THRU", inner + ".",
                both + ".", show(),
                inner + ".", show(), "EXIT PARAGRAPH.", show(),
                behind + ". EXIT.", show());
    }

    /** The PERFORM stays open and ends much later, when the run comes back to the paragraph. */
    private String jumpOutAndBack() {
        String first = names.paragraph();
        String performed = names.paragraph();
        String outside = names.paragraph();
        String behind = names.paragraph();
        String runs = counter();
        return lines(
                first + ". PERFORM", performed + ".", show(), "GO TO", behind + ".",
                performed + ". ADD 1 TO", runs + ".", "IF", runs, "= 1 GO TO", outside, "END-IF.", show(),
                outside + ".", show(), "IF", runs, "= 1 GO TO", performed, "END-IF.",
                behind + ". CONTINUE.");
    }

    /** Two PERFORMs stay open, because the inner one never ends. */
    private String jumpPastTheEnd() {
        String first = names.paragraph();
        String outer = names.paragraph();
        String inner = names.paragraph();
        String last = names.paragraph();
        return lines(
                first + ". PERFORM", outer, "THRU", last + ".", show(),
                outer + ". PERFORM", inner + ".", show(),
                inner + ".", oneOf("GO TO ", "GO ") + last + ".",
                last + ".", show());
    }

    /** EXIT SECTION in the last paragraph of a section does not end the PERFORM of this paragraph. */
    private String exitPastTheEnd() {
        String section = names.paragraph();
        String last = names.paragraph();
        String next = names.paragraph();
        return lines(
                section + " SECTION. PERFORM", last + ".", show(),
                last + ".", show(), "EXIT SECTION.", maybe(show()),
                next + " SECTION.", show());
    }

    /** A section with statements in front of its first paragraph, and a way out in front of the last one. */
    private String sections() {
        String first = names.paragraph();
        String section = names.paragraph();
        String one = names.paragraph();
        String two = names.paragraph();
        String three = names.paragraph();
        String behind = names.paragraph();
        return lines(
                first + ". PERFORM", section + ".", show(), "GO TO", behind + ".",
                section + " SECTION.", show(), "EXIT PARAGRAPH.", show(),
                one + ".", show(),
                two + ".", show(), "EXIT SECTION.", show(),
                three + ".", show(),
                behind + " SECTION. EXIT.", show());
    }

    /** Two paragraphs with the same name. */
    private String sameNames() {
        String one = names.paragraph();
        String two = names.paragraphLike(one);
        String same = names.paragraphLike(one);
        String behind = names.paragraph();
        return lines(
                one + " SECTION. PERFORM", same, oneOf("OF ", "IN ") + two + ". GO TO", two + ".",
                same + ".", show(),
                two + " SECTION. PERFORM", same + ".", show(), "GO TO", behind + ".",
                same + ".", show(),
                behind + " SECTION. CONTINUE.");
    }

    /** Numbers that name no paragraph, that have decimal places, or that not every way to read them gives. */
    private String choices() {
        String first = names.paragraph();
        String two = names.paragraph();
        String three = names.paragraph();
        String four = names.paragraph();
        String five = names.paragraph();
        String none = item(oneOf("9", "S9(3)"));
        String tenths = item(oneOf("9V9", "S9(2)V9(2)"));
        // Two more than the first number that does not fit into 32 bits.
        String tooLong = fresh(oneOf("9(10)", "S9(11)", "9(12)"), "4294967298");
        String bad = choices.oneIn(3)
                ? fresh("S9(3)", quoted(" 01")) : fresh("9(2)", quoted(choices.pick("ABCPQR") + "1"));
        String noNumber = oneOf("0", "3", "4");
        String nothingChosen = lines(
                "MOVE", noNumber, "TO", none + ".",
                "GO TO", two, three, oneOf("DEPENDING ON ", "DEPENDING ") + none + ".", show());
        String nothingChosenInWhen = lines(
                "MOVE", noNumber, "TO", none + ".",
                "EVALUATE", none, "WHEN", noNumber, "GO TO", two, three, "DEPENDING ON", none,
                oneOf("WHEN ANY", "WHEN OTHER"), "DISPLAY", letter(), "END-EVALUATE.");
        String decimalPlaces = lines(
                "MOVE 1." + choices.between(5, 9), "TO", tenths + ".",
                "GO TO", two, three, "DEPENDING ON", tenths + ".");
        return lines(
                first + ".", oneOf(nothingChosen, nothingChosenInWhen, nothingChosenInWhen),
                oneOf("", decimalPlaces, decimalPlaces),
                two + ".", "GO TO", three, four, "DEPENDING ON", tooLong + ".",
                three + ".", show(),
                four + ".", "GO TO", five, "DEPENDING ON", bad + ".", show(),
                five + ".", show());
    }

    /** The range starts behind its end. The run gets there only if it jumps back. */
    private String endInFront() {
        String first = names.paragraph();
        String end = names.paragraph();
        String start = names.paragraph();
        String range = lines(
                first + ". PERFORM", start, "THRU", end + ".", show(), end + ".", show(), start + ".", show());
        if (choices.below(5) < 3) {
            return range;
        }
        String runs = counter();
        return lines(range, "IF", runs, "= 0 ADD 1 TO", runs, "GO TO", end, "END-IF.");
    }
}

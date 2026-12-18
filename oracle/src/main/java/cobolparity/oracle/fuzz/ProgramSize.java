package cobolparity.oracle.fuzz;

import cobolparity.oracle.generator.Look;
import cobolparity.oracle.generator.Picture;
import cobolparity.oracle.generator.SourceItem;
import cobolparity.oracle.generator.SourceProgram;
import cobolparity.oracle.generator.SourceProgram.EmptyData;
import cobolparity.oracle.generator.SourceStatement;
import cobolparity.oracle.generator.SourceStatement.Display;
import cobolparity.oracle.generator.SourceStatement.Move;
import cobolparity.oracle.generator.SourceStatement.Stop;
import cobolparity.oracle.generator.Term;
import java.util.Comparator;
import java.util.List;

/**
 * How much there is to read in a program. The shrinker only tries programs that are smaller than the one it
 * has. No number here can go below zero, so it has to end.
 *
 * @param terms operands, receivers, senders and values, and the words of NO ADVANCING
 * @param symbols the characters of literals, and the length, sign and decimal point of pictures
 * @param names the characters of all names
 * @param oddities everything that is not written in the plainest way
 */
record ProgramSize(int statements, int items, int terms, int symbols, int names, int oddities)
        implements Comparable<ProgramSize> {

    private static final Comparator<ProgramSize> ORDER = Comparator.comparingInt(ProgramSize::statements)
            .thenComparingInt(ProgramSize::items)
            .thenComparingInt(ProgramSize::terms)
            .thenComparingInt(ProgramSize::symbols)
            .thenComparingInt(ProgramSize::names)
            .thenComparingInt(ProgramSize::oddities);

    /** Decided by the first number that differs. */
    @Override
    public int compareTo(ProgramSize other) {
        return ORDER.compare(this, other);
    }

    static ProgramSize of(SourceProgram program) {
        int terms = 0;
        int symbols = 0;
        int names = program.name().length();
        int oddities = program.linesAtEnd().size()
                + one(program.emptyData() != EmptyData.NOTHING)
                + oddities(program.openingLooks())
                + oddities(program.procedureLooks());
        for (SourceItem item : program.items()) {
            Picture picture = item.picture();
            symbols += picture.length()
                    + one(picture.signed())
                    + one(picture.scale() > 0 || picture.idlePoint());
            names += item.name().length();
            oddities += oddities(item);
            if (item.value().isPresent()) {
                terms++;
                symbols += symbols(item.value().get());
                oddities += oddities(item.value().get());
            }
        }
        for (SourceStatement statement : program.statements()) {
            oddities += one(!statement.period()) + oddities(statement.looks());
            switch (statement) {
                case Display display -> {
                    terms += display.operands().size();
                    terms += display.advancing().isEmpty() ? 0 : display.advancing().split(" ").length;
                    for (Term operand : display.operands()) {
                        symbols += symbols(operand);
                        oddities += oddities(operand);
                    }
                }
                case Move move -> {
                    terms += 1 + move.receivers().size();
                    symbols += symbols(move.sender());
                    oddities += oddities(move.sender());
                }
                case Stop stop -> {}
            }
        }
        return new ProgramSize(
                program.statements().size(), program.items().size(), terms, symbols, names, oddities);
    }

    /** An item counts with its picture, not where it is used. */
    private static int symbols(Term term) {
        return term instanceof Term.Item ? 0 : term.written().length();
    }

    private static int oddities(Term term) {
        return one(term instanceof Term.Text text && text.quote() != '"');
    }

    private static int oddities(SourceItem item) {
        SourceItem.Wording plain = SourceItem.Wording.PLAIN;
        return one(!item.level().equals("01"))
                + one(item.picture().form() != Picture.Form.COUNTED)
                + one(item.wording().order() != plain.order())
                + one(!item.wording().picture().equals(plain.picture()))
                + one(!item.wording().value().equals(plain.value()))
                + one(!item.wording().usage().equals(plain.usage()))
                + oddities(item.looks());
    }

    private static int oddities(List<Look> looks) {
        return looks.stream().mapToInt(ProgramSize::oddities).sum();
    }

    private static int oddities(Look look) {
        Look plain = Look.PLAIN;
        return one(look.column() != plain.column())
                + one(look.extraSpaces() != plain.extraSpaces())
                + one(look.letters() != plain.letters())
                + one(look.runsOn() != plain.runsOn())
                + one(look.continuationColumn() != plain.continuationColumn())
                + one(look.dropsSpaces() != plain.dropsSpaces())
                + look.linesBefore().size()
                + one(!look.sequence().isEmpty())
                + one(!look.beyond().isEmpty());
    }

    private static int one(boolean condition) {
        return condition ? 1 : 0;
    }
}

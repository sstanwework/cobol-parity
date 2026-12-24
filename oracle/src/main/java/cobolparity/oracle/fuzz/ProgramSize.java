package cobolparity.oracle.fuzz;

import cobolparity.oracle.generator.Calculation.Computed;
import cobolparity.oracle.generator.Calculation.Listing;
import cobolparity.oracle.generator.Formula;
import cobolparity.oracle.generator.Look;
import cobolparity.oracle.generator.Picture;
import cobolparity.oracle.generator.Selection;
import cobolparity.oracle.generator.SourceCondition;
import cobolparity.oracle.generator.SourceConditionName;
import cobolparity.oracle.generator.SourceItem;
import cobolparity.oracle.generator.SourceLoop;
import cobolparity.oracle.generator.SourceProcedure;
import cobolparity.oracle.generator.SourceProgram;
import cobolparity.oracle.generator.SourceProgram.EmptyData;
import cobolparity.oracle.generator.SourceStatement;
import cobolparity.oracle.generator.SourceStatement.Arithmetic;
import cobolparity.oracle.generator.SourceStatement.Continue;
import cobolparity.oracle.generator.SourceStatement.Display;
import cobolparity.oracle.generator.SourceStatement.Evaluate;
import cobolparity.oracle.generator.SourceStatement.Exit;
import cobolparity.oracle.generator.SourceStatement.GoTo;
import cobolparity.oracle.generator.SourceStatement.If;
import cobolparity.oracle.generator.SourceStatement.Initialize;
import cobolparity.oracle.generator.SourceStatement.InlinePerform;
import cobolparity.oracle.generator.SourceStatement.Move;
import cobolparity.oracle.generator.SourceStatement.Perform;
import cobolparity.oracle.generator.SourceStatement.Receiver;
import cobolparity.oracle.generator.SourceStatement.Set;
import cobolparity.oracle.generator.SourceStatement.Stop;
import cobolparity.oracle.generator.SourceStatement.When;
import cobolparity.oracle.generator.Statements;
import cobolparity.oracle.generator.Term;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * How much there is to read in a program. The shrinker only tries programs that are smaller than the one it
 * has. No number here can go below zero, so it has to end.
 *
 * @param statements counting those in SIZE ERROR phrases, branches and loops
 * @param headers of paragraphs and sections. SECTION is a term
 * @param terms operands, receivers, senders and values, the words of NO ADVANCING and ROUNDED, the operators and
 *     parentheses of formulas and conditions, condition names, SIZE ERROR phrases and WHENs, the names of paragraphs
 *     and sections, the items that VARYING steps, TIMES, UNTIL and TEST AFTER, each REDEFINES and OCCURS, and what
 *     stands between the parentheses of references, as {@link Reference#termsInside} counts it
 * @param symbols the characters of literals, the length, sign and decimal point of pictures, and the number of
 *     occurrences of each table, so that a table with fewer is smaller
 * @param names the characters of all names
 * @param oddities the characters of operators in conditions, everything that is not written in the plainest way,
 *     each name of an item or condition name other than the one {@link Simplifications#plainNames} gives it,
 *     each EXIT, and each STOP RUN in a branch or phrase, where a CONTINUE would stand as well
 */
record ProgramSize(int statements, int headers, int items, int terms, int symbols, int names, int oddities)
        implements Comparable<ProgramSize> {

    private static final Comparator<ProgramSize> ORDER = Comparator.comparingInt(ProgramSize::statements)
            .thenComparingInt(ProgramSize::headers)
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
        Counter counter = new Counter();
        counter.names = program.name().length();
        counter.oddities = program.linesAtEnd().size()
                + one(program.emptyData() != EmptyData.NOTHING)
                + oddities(program.openingLooks())
                + oddities(program.procedureLooks());
        ItemTree.paths(program.items()).forEach(path -> counter.add(ItemTree.at(program.items(), path)));
        // A name that is not the plainest one for its place, where renaming saves no character
        Simplifications.plainNames(program.items()).forEach(name ->
                counter.oddities += one(!name.getKey().equals(name.getValue())));
        program.procedures().forEach(counter::add);
        Statements.visit(program.allStatements(), counter::add);
        // Where something has to stand in a branch or phrase, CONTINUE is plainer than STOP RUN, as it is than EXIT.
        Statements.visit(program.allStatements(), statement -> statement.bodies().forEach(body ->
                counter.oddities += (int) body.stream().filter(Stop.class::isInstance).count()));
        // What stands between the parentheses of each reference, wherever it stands
        SimplerRecords.withReferences(program, written -> {
            counter.terms += Reference.termsInside(written);
            return written;
        });
        return new ProgramSize(
                counter.statements,
                program.procedures().size(),
                ItemTree.paths(program.items()).size(),
                counter.terms,
                counter.symbols,
                counter.names,
                counter.oddities);
    }

    private static final class Counter {
        private int statements;
        private int terms;
        private int symbols;
        private int names;
        private int oddities;

        /** One item, without those below it. */
        void add(SourceItem item) {
            item.pictureClause().ifPresent(picture -> symbols += picture.length()
                    + one(picture.signed())
                    + one(picture.scale() > 0 || picture.idlePoint()));
            names += item.name().length();
            item.redefines().ifPresent(redefined -> {
                terms++;
                names += redefined.length();
            });
            item.occurs().ifPresent(occurs -> {
                terms++;
                symbols += occurs.count();
            });
            oddities += oddities(item);
            item.value().ifPresent(this::add);
            item.conditionNames().forEach(this::add);
        }

        void add(SourceConditionName name) {
            terms++;
            names += name.name().length();
            oddities += oddities(name);
            for (SourceConditionName.Range range : name.values()) {
                add(range.low());
                range.high().ifPresent(this::add);
            }
            name.whenFalse().ifPresent(this::add);
        }

        void add(SourceProcedure procedure) {
            terms += one(procedure.isSection());
            names += procedure.name().length();
            oddities += oddities(procedure.looks());
        }

        void add(SourceProcedure.Name name) {
            terms += 1 + one(!name.qualifier().isEmpty());
            oddities += one(name.qualifier().startsWith("IN "));
        }

        void add(SourceLoop loop) {
            terms += one(loop.testsAfter());
            switch (loop) {
                case SourceLoop.Once once -> {}
                case SourceLoop.Times times -> terms++;
                case SourceLoop.Until until -> {
                    terms++;
                    addTest(until.test());
                }
                case SourceLoop.Varying varying -> {
                    terms += varying.levels().size();
                    addTest(varying.test());
                }
            }
            loop.terms().forEach(this::add);
            loop.conditions().forEach(this::add);
        }

        private void addTest(String words) {
            oddities += one(!words.isEmpty() && !words.equals("TEST AFTER"));
        }

        void add(Term term) {
            terms++;
            // An item counts with its picture, not where it is used.
            symbols += term instanceof Term.Item ? 0 : term.written().length();
            oddities += one(term instanceof Term.Text text && text.quote() != '"');
        }

        void add(Receiver receiver) {
            terms += 1 + one(receiver.rounded());
        }

        void add(Formula formula) {
            if (formula instanceof Formula.Value value) {
                add(value.term());
            } else {
                terms++;
            }
            formula.parts().forEach(this::add);
        }

        /** The operator counts, and so does the place of a side that is left out. */
        void add(SourceCondition condition) {
            terms++;
            switch (condition) {
                case SourceCondition.Relation relation -> addOperator(relation.operator());
                case SourceCondition.Test test -> addOperator(test.words());
                case SourceCondition.Distributed distributed -> {
                    terms++;
                    addOperator(distributed.operator());
                }
                default -> {}
            }
            condition.sides().forEach(this::add);
            condition.parts().forEach(this::add);
        }

        private void addOperator(String words) {
            String shortest = SourceCondition.shortest(words);
            terms += one(shortest.contains("NOT "));
            oddities += words.length();
        }

        void add(Selection selection) {
            switch (selection) {
                case Selection.Any any -> {}
                case Selection.Truth truth -> terms++;
                case Selection.Whole whole -> add(whole.condition());
                case Selection.Values values -> {
                    terms += one(values.negated());
                    oddities += one(!values.thru().equals("THRU"));
                    add(values.low());
                    values.high().ifPresent(this::add);
                }
            }
        }

        void add(SourceStatement statement) {
            statements++;
            oddities += one(!statement.period()) + oddities(statement.looks());
            switch (statement) {
                case Display display -> {
                    display.operands().forEach(this::add);
                    terms += display.advancing().isEmpty() ? 0 : display.advancing().split(" ").length;
                }
                case Move move -> {
                    add(move.sender());
                    terms += move.receivers().size();
                }
                case Initialize initialize -> terms += initialize.operands().size();
                case Arithmetic arithmetic -> {
                    switch (arithmetic.calculation()) {
                        case Computed computed -> add(computed.formula());
                        case Listing listing -> {
                            listing.operands().forEach(this::add);
                            listing.other().ifPresent(this::add);
                            listing.remainder().ifPresent(this::add);
                        }
                    }
                    arithmetic.receivers().forEach(this::add);
                    terms += arithmetic.phrases().size();
                    oddities += one(arithmetic.endWord());
                    arithmetic.phrases().forEach(phrase -> oddities += one(!phrase.on()));
                }
                case If choice -> {
                    add(choice.condition());
                    oddities += one(choice.then()) + one(choice.endWord());
                }
                case Evaluate evaluate -> {
                    evaluate.subjects().forEach(this::add);
                    for (When when : evaluate.whens()) {
                        terms += when.alternatives().size();
                        when.alternatives().forEach(objects -> objects.forEach(this::add));
                    }
                    oddities += one(evaluate.endWord());
                }
                case Set set -> set.settings().forEach(setting -> terms += 1 + setting.names().size());
                case Perform perform -> {
                    add(perform.first());
                    perform.last().ifPresent(this::add);
                    add(perform.loop());
                    oddities += one(!perform.thru().equals("THRU"));
                }
                case InlinePerform perform -> add(perform.loop());
                case GoTo jump -> {
                    jump.targets().forEach(this::add);
                    terms += one(!jump.number().isEmpty());
                    oddities += one(!jump.words().equals("GO TO")) + one(jump.depending().equals("DEPENDING"));
                }
                // Where something has to stand, CONTINUE is the plainest.
                case Exit exit -> oddities++;
                case Continue nothing -> {}
                case Stop stop -> {}
            }
        }
    }

    private static int oddities(SourceConditionName name) {
        SourceConditionName.Wording plain = SourceConditionName.Wording.PLAIN;
        return one(!name.wording().values().equals(plain.values()))
                + one(!name.wording().thru().equals(plain.thru()))
                + one(!name.wording().whenFalse().equals(plain.whenFalse()))
                + oddities(name.looks());
    }

    private static int oddities(SourceItem item) {
        SourceItem.Wording plain = SourceItem.Wording.PLAIN;
        return one(!item.level().equals(plainLevel(item.level())))
                + one(item.pictureClause().filter(picture -> picture.form() != Picture.Form.COUNTED).isPresent())
                + one(item.occurs().filter(SourceItem.Occurs::times).isPresent())
                + one(item.wording().order() != plain.order())
                + one(!item.wording().picture().equals(plain.picture()))
                + one(!item.wording().value().equals(plain.value()))
                + one(!item.wording().usage().equals(plain.usage()))
                + oddities(item.looks());
    }

    /** {@code 01} for an entry at level 01 or 77, and two digits below a group. */
    static String plainLevel(String level) {
        return level.equals("77") ? "01" : String.format(Locale.ROOT, "%02d", Integer.parseInt(level));
    }

    private static int oddities(List<Look> looks) {
        return looks.stream().mapToInt(ProgramSize::oddities).sum();
    }

    private static int oddities(Look look) {
        Look plain = Look.PLAIN;
        return one(look.column() != plain.column())
                + one(look.extraSpaces() != plain.extraSpaces())
                + one(look.tight())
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

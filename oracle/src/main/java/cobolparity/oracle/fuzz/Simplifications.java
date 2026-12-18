package cobolparity.oracle.fuzz;

import cobolparity.oracle.generator.Look;
import cobolparity.oracle.generator.Picture;
import cobolparity.oracle.generator.SourceItem;
import cobolparity.oracle.generator.SourceItem.Wording;
import cobolparity.oracle.generator.SourceProgram;
import cobolparity.oracle.generator.SourceProgram.EmptyData;
import cobolparity.oracle.generator.SourceStatement;
import cobolparity.oracle.generator.SourceStatement.Display;
import cobolparity.oracle.generator.SourceStatement.Move;
import cobolparity.oracle.generator.SourceStatement.Stop;
import cobolparity.oracle.generator.Term;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/**
 * The ways to make a program simpler. Each one lists the programs to try for a given program, the most
 * promising first, always in the same order. Some of them are not smaller or not in the subset. The
 * shrinker sorts those out.
 */
final class Simplifications {
    /** In the order in which they are used: first what removes most, last what is only about looks. */
    static final List<Function<SourceProgram, List<SourceProgram>>> ALL = List.of(
            program -> List.of(program.withPlainLayout()),
            Simplifications::fewerStatements,
            Simplifications::fewerItems,
            Simplifications::fewerTerms,
            Simplifications::shorterLiterals,
            Simplifications::smallerPictures,
            Simplifications::shorterNames,
            Simplifications::plainerWording,
            Simplifications::plainerLayout);

    private static final int ASPECTS_OF_A_LOOK = 9;

    private Simplifications() {}

    /** A stretch of a list or text. */
    private record Part(int from, int to) {
        /** A list may be shorter than the part says, as the one with the looks often is. */
        <T> List<T> removedFrom(List<T> list) {
            List<T> rest = new ArrayList<>(list.subList(0, Math.min(from, list.size())));
            rest.addAll(list.subList(Math.min(to, list.size()), list.size()));
            return rest;
        }

        String removedFrom(String text) {
            return text.substring(0, from) + text.substring(to);
        }

        Part movedBy(int distance) {
            return new Part(from + distance, to + distance);
        }
    }

    /** All of it, then its halves, then its quarters, and at last each single element. */
    private static List<Part> partsOf(int length) {
        List<Part> parts = new ArrayList<>();
        for (int size = length; size > 0; size = size == 1 ? 0 : (size + 1) / 2) {
            for (int from = 0; from < length; from += size) {
                parts.add(new Part(from, Math.min(from + size, length)));
            }
        }
        return parts;
    }

    /** The first one is a STOP RUN and nothing else, for a difference that needs no statement. */
    private static List<SourceProgram> fewerStatements(SourceProgram program) {
        return partsOf(program.statements().size()).stream()
                .map(part -> with(program, program.items(), part.removedFrom(program.statements())))
                .toList();
    }

    /** Without some items, and without everything that mentions them. */
    private static List<SourceProgram> fewerItems(SourceProgram program) {
        List<SourceProgram> candidates = new ArrayList<>();
        for (Part part : partsOf(program.items().size())) {
            List<String> names = program.items().subList(part.from(), part.to()).stream()
                    .map(SourceItem::name)
                    .toList();
            List<SourceStatement> statements = new ArrayList<>();
            for (SourceStatement statement : program.statements()) {
                without(statement, names).ifPresent(statements::add);
            }
            candidates.add(with(program, part.removedFrom(program.items()), statements));
        }
        return candidates;
    }

    private static Optional<SourceStatement> without(SourceStatement statement, List<String> names) {
        return switch (statement) {
            case Display display -> {
                Optional<SourceStatement> rest = Optional.of(display);
                for (int i = display.operands().size() - 1; i >= 0; i--) {
                    if (display.operands().get(i) instanceof Term.Item item && names.contains(item.name())) {
                        Part operand = new Part(i, i + 1);
                        rest = rest.flatMap(left -> withoutOperands((Display) left, operand));
                    }
                }
                yield rest;
            }
            case Move move -> {
                if (move.sender() instanceof Term.Item item && names.contains(item.name())) {
                    yield Optional.empty();
                }
                Optional<SourceStatement> rest = Optional.of(move);
                for (int i = move.receivers().size() - 1; i >= 0; i--) {
                    if (names.contains(move.receivers().get(i))) {
                        Part receiver = new Part(i, i + 1);
                        rest = rest.flatMap(left -> withoutReceivers((Move) left, receiver));
                    }
                }
                yield rest;
            }
            case Stop stop -> Optional.of(stop);
        };
    }

    /** Removes operands together with their layout, so that the others keep theirs. */
    private static Optional<SourceStatement> withoutOperands(Display display, Part part) {
        List<Term> operands = part.removedFrom(display.operands());
        // DISPLAY is in front of the first operand.
        List<Look> looks = part.movedBy(1).removedFrom(display.looks());
        return operands.isEmpty()
                ? Optional.empty()
                : Optional.of(new Display(operands, display.advancing(), display.period(), looks));
    }

    /** Removes receivers together with their layout. */
    private static Optional<SourceStatement> withoutReceivers(Move move, Part part) {
        List<String> receivers = part.removedFrom(move.receivers());
        // MOVE, the sender and TO are in front of the first receiver.
        List<Look> looks = part.movedBy(3).removedFrom(move.looks());
        return receivers.isEmpty()
                ? Optional.empty()
                : Optional.of(new Move(move.sender(), receivers, move.period(), looks));
    }

    /** Fewer operands and receivers, and items without a value. */
    private static List<SourceProgram> fewerTerms(SourceProgram program) {
        List<SourceProgram> candidates = new ArrayList<>();
        for (int i = 0; i < program.statements().size(); i++) {
            switch (program.statements().get(i)) {
                case Display display -> {
                    for (Part part : partsOf(display.operands().size())) {
                        candidates.add(withStatement(program, i, withoutOperands(display, part)));
                    }
                    candidates.add(withStatement(program, i, Optional.of(
                            new Display(display.operands(), "", display.period(), display.looks()))));
                }
                case Move move -> {
                    for (Part part : partsOf(move.receivers().size())) {
                        candidates.add(withStatement(program, i, withoutReceivers(move, part)));
                    }
                }
                case Stop stop -> {}
            }
        }
        for (int i = 0; i < program.items().size(); i++) {
            candidates.add(withItem(program, i, withValue(program.items().get(i), Optional.empty())));
        }
        return candidates;
    }

    private static List<SourceProgram> shorterLiterals(SourceProgram program) {
        return withOtherTerms(program, Simplifications::shorter);
    }

    private static List<Term> shorter(Term term) {
        return switch (term) {
            case Term.Text text -> partsOf(text.content().length()).stream()
                    .map(part -> part.removedFrom(text.content()))
                    .filter(content -> !content.isEmpty())
                    .<Term>map(content -> new Term.Text(content, text.quote()))
                    .toList();
            case Term.Number number -> partsOf(number.written().length()).stream()
                    .map(part -> part.removedFrom(number.written()))
                    .filter(written -> written.matches("[+-]?[0-9]+(\\.[0-9]+)?|[+-]?\\.[0-9]+"))
                    .<Term>map(Term.Number::new)
                    .toList();
            case Term.Figurative constant -> List.of(new Term.Figurative(constant.isSpace() ? "SPACE" : "ZERO"));
            case Term.Item item -> List.of();
        };
    }

    /** One program for each other way to write a term, wherever the term stands. */
    private static List<SourceProgram> withOtherTerms(SourceProgram program, Function<Term, List<Term>> others) {
        List<SourceProgram> candidates = new ArrayList<>();
        for (int i = 0; i < program.items().size(); i++) {
            SourceItem item = program.items().get(i);
            for (Term value : item.value().map(others).orElse(List.of())) {
                candidates.add(withItem(program, i, withValue(item, Optional.of(value))));
            }
        }
        for (int i = 0; i < program.statements().size(); i++) {
            switch (program.statements().get(i)) {
                case Display display -> {
                    for (int j = 0; j < display.operands().size(); j++) {
                        for (Term operand : others.apply(display.operands().get(j))) {
                            List<Term> operands = new ArrayList<>(display.operands());
                            operands.set(j, operand);
                            candidates.add(withStatement(program, i, Optional.of(new Display(
                                    operands, display.advancing(), display.period(), display.looks()))));
                        }
                    }
                }
                case Move move -> {
                    for (Term sender : others.apply(move.sender())) {
                        candidates.add(withStatement(program, i, Optional.of(
                                new Move(sender, move.receivers(), move.period(), move.looks()))));
                    }
                }
                case Stop stop -> {}
            }
        }
        return candidates;
    }

    private static List<SourceProgram> smallerPictures(SourceProgram program) {
        List<UnaryOperator<Picture>> steps = List.of(
                picture -> withDigits(picture, 0, picture.scale()),
                picture -> withDigits(picture, picture.whole(), 0),
                picture -> withDigits(picture, picture.whole() + picture.scale(), 0),
                picture -> withDigits(picture, picture.whole() / 2, picture.scale()),
                picture -> withDigits(picture, picture.whole(), picture.scale() / 2),
                picture -> withDigits(picture, picture.whole() - 1, picture.scale()),
                picture -> withDigits(picture, picture.whole(), picture.scale() - 1),
                picture -> new Picture(
                        picture.text(), picture.whole(), picture.scale(), false, picture.idlePoint(), picture.form()),
                picture -> new Picture(
                        picture.text(), picture.whole(), picture.scale(), picture.signed(), false, picture.form()));
        return withOtherItems(program, steps.stream()
                .<UnaryOperator<SourceItem>>map(step -> item -> withPicture(item, step.apply(item.picture())))
                .toList());
    }

    /** The picture with another length, or as it is if nothing would be left of it. */
    private static Picture withDigits(Picture picture, int whole, int scale) {
        if (whole < 0 || scale < 0 || whole + scale == 0) {
            return picture;
        }
        return new Picture(picture.text(), whole, scale, picture.signed(), picture.idlePoint(), picture.form());
    }

    private static List<SourceProgram> shorterNames(SourceProgram program) {
        List<SourceProgram> candidates = new ArrayList<>();
        SourceProgram allRenamed = program;
        for (int i = 0; i < program.items().size(); i++) {
            allRenamed = renamed(allRenamed, i);
        }
        candidates.add(allRenamed);
        for (int i = 0; i < program.items().size(); i++) {
            candidates.add(renamed(program, i));
        }
        candidates.add(new SourceProgram(
                "SMALL",
                program.emptyData(),
                program.items(),
                program.statements(),
                program.openingLooks(),
                program.procedureLooks(),
                program.linesAtEnd()));
        return candidates;
    }

    /** The program with a letter as the name of an item, or as it is if that name is taken. */
    private static SourceProgram renamed(SourceProgram program, int index) {
        String name = (char) ('A' + index % 26) + (index < 26 ? "" : String.valueOf(index / 26));
        if (program.items().stream().anyMatch(item -> item.name().equals(name))) {
            return program;
        }
        SourceItem item = program.items().get(index);
        List<SourceItem> items = new ArrayList<>(program.items());
        items.set(index, new SourceItem(
                item.level(), name, item.picture(), item.value(), item.wording(), item.looks()));
        UnaryOperator<String> rename = old -> old.equals(item.name()) ? name : old;
        UnaryOperator<Term> renameTerm =
                term -> term instanceof Term.Item used ? new Term.Item(rename.apply(used.name())) : term;
        List<SourceStatement> statements = new ArrayList<>();
        for (SourceStatement statement : program.statements()) {
            statements.add(switch (statement) {
                case Display display -> new Display(
                        display.operands().stream().map(renameTerm).toList(),
                        display.advancing(),
                        display.period(),
                        display.looks());
                case Move move -> new Move(
                        renameTerm.apply(move.sender()),
                        move.receivers().stream().map(rename).toList(),
                        move.period(),
                        move.looks());
                case Stop stop -> stop;
            });
        }
        return with(program, items, statements);
    }

    private static List<SourceProgram> plainerWording(SourceProgram program) {
        List<SourceProgram> candidates = new ArrayList<>(withOtherItems(program, List.of(
                item -> withLevel(withWording(withPicture(item, counted(item.picture())), Wording.PLAIN), "01"),
                item -> withLevel(item, "01"),
                item -> withPicture(item, counted(item.picture())),
                item -> withWording(item, new Wording(
                        0, item.wording().picture(), item.wording().value(), item.wording().usage())),
                item -> withWording(item, new Wording(
                        item.wording().order(), "PIC", item.wording().value(), item.wording().usage())),
                item -> withWording(item, new Wording(
                        item.wording().order(), item.wording().picture(), "VALUE", item.wording().usage())),
                item -> withWording(item, new Wording(
                        item.wording().order(), item.wording().picture(), item.wording().value(), "")))));
        candidates.addAll(withOtherTerms(program, term ->
                term instanceof Term.Text text ? List.of(new Term.Text(text.content(), '"')) : List.of()));
        candidates.add(with(program, program.items(), program.statements().stream()
                .map(statement -> statement.with(true, statement.looks()))
                .toList()));
        for (int i = 0; i < program.statements().size(); i++) {
            SourceStatement statement = program.statements().get(i);
            candidates.add(withStatement(program, i, Optional.of(statement.with(true, statement.looks()))));
        }
        candidates.add(new SourceProgram(
                program.name(),
                EmptyData.NOTHING,
                program.items(),
                program.statements(),
                program.openingLooks(),
                program.procedureLooks(),
                program.linesAtEnd()));
        return candidates;
    }

    private static Picture counted(Picture picture) {
        return new Picture(
                picture.text(),
                picture.whole(),
                picture.scale(),
                picture.signed(),
                picture.idlePoint(),
                Picture.Form.COUNTED);
    }

    /** For a difference that needs some of the layout: plain for fewer and fewer of the tokens. */
    private static List<SourceProgram> plainerLayout(SourceProgram program) {
        List<SourceProgram> candidates = new ArrayList<>();
        for (Part part : partsOf(program.linesAtEnd().size())) {
            candidates.add(new SourceProgram(
                    program.name(),
                    program.emptyData(),
                    program.items(),
                    program.statements(),
                    program.openingLooks(),
                    program.procedureLooks(),
                    part.removedFrom(program.linesAtEnd())));
        }
        List<Look> looks = looks(program);
        for (Part part : partsOf(looks.size())) {
            List<Look> plainer = new ArrayList<>(looks);
            plainer.subList(part.from(), part.to()).replaceAll(look -> Look.PLAIN);
            candidates.add(withLooks(program, plainer));
        }
        for (int i = 0; i < looks.size(); i++) {
            for (int aspect = 0; aspect < ASPECTS_OF_A_LOOK; aspect++) {
                List<Look> plainer = new ArrayList<>(looks);
                plainer.set(i, plainer(looks.get(i), aspect));
                candidates.add(withLooks(program, plainer));
            }
        }
        return candidates;
    }

    /** The look with one of its aspects plain. */
    private static Look plainer(Look look, int aspect) {
        Look plain = Look.PLAIN;
        return new Look(
                (aspect == 0 ? plain : look).column(),
                (aspect == 1 ? plain : look).extraSpaces(),
                (aspect == 2 ? plain : look).letters(),
                (aspect == 3 ? plain : look).runsOn(),
                (aspect == 4 ? plain : look).continuationColumn(),
                (aspect == 5 ? plain : look).dropsSpaces(),
                (aspect == 6 ? plain : look).linesBefore(),
                (aspect == 7 ? plain : look).sequence(),
                (aspect == 8 ? plain : look).beyond());
    }

    /** All looks of the program, in the order of the source. */
    private static List<Look> looks(SourceProgram program) {
        List<Look> looks = new ArrayList<>(program.openingLooks());
        program.items().forEach(item -> looks.addAll(item.looks()));
        looks.addAll(program.procedureLooks());
        program.statements().forEach(statement -> looks.addAll(statement.looks()));
        return looks;
    }

    /** The reverse of {@link #looks}. */
    private static SourceProgram withLooks(SourceProgram program, List<Look> looks) {
        int next = program.openingLooks().size();
        List<Look> opening = looks.subList(0, next);
        List<SourceItem> items = new ArrayList<>();
        for (SourceItem item : program.items()) {
            items.add(item.withLooks(looks.subList(next, next + item.looks().size())));
            next += item.looks().size();
        }
        List<Look> procedure = looks.subList(next, next + program.procedureLooks().size());
        next += program.procedureLooks().size();
        List<SourceStatement> statements = new ArrayList<>();
        for (SourceStatement statement : program.statements()) {
            statements.add(statement.with(
                    statement.period(), looks.subList(next, next + statement.looks().size())));
            next += statement.looks().size();
        }
        return new SourceProgram(
                program.name(), program.emptyData(), items, statements, opening, procedure, program.linesAtEnd());
    }

    /** Each step for all items at once, because a difference can need two that are alike, then for each. */
    private static List<SourceProgram> withOtherItems(SourceProgram program, List<UnaryOperator<SourceItem>> steps) {
        List<SourceProgram> candidates = new ArrayList<>();
        for (UnaryOperator<SourceItem> step : steps) {
            candidates.add(with(program, program.items().stream().map(step).toList(), program.statements()));
        }
        for (int i = 0; i < program.items().size(); i++) {
            for (UnaryOperator<SourceItem> step : steps) {
                candidates.add(withItem(program, i, step.apply(program.items().get(i))));
            }
        }
        return candidates;
    }

    /** The program with another statement in this place, or with none there. */
    private static SourceProgram withStatement(
            SourceProgram program, int index, Optional<SourceStatement> statement) {
        List<SourceStatement> statements = new ArrayList<>(program.statements());
        statements.remove(index);
        statement.ifPresent(changed -> statements.add(index, changed));
        return with(program, program.items(), statements);
    }

    private static SourceProgram withItem(SourceProgram program, int index, SourceItem item) {
        List<SourceItem> items = new ArrayList<>(program.items());
        items.set(index, item);
        return with(program, items, program.statements());
    }

    private static SourceItem withLevel(SourceItem item, String level) {
        return new SourceItem(level, item.name(), item.picture(), item.value(), item.wording(), item.looks());
    }

    private static SourceItem withValue(SourceItem item, Optional<Term> value) {
        return new SourceItem(item.level(), item.name(), item.picture(), value, item.wording(), item.looks());
    }

    private static SourceItem withPicture(SourceItem item, Picture picture) {
        return new SourceItem(item.level(), item.name(), picture, item.value(), item.wording(), item.looks());
    }

    private static SourceItem withWording(SourceItem item, Wording wording) {
        return new SourceItem(item.level(), item.name(), item.picture(), item.value(), wording, item.looks());
    }

    /** With other items and statements. There has to be a statement, so without any it gets a STOP RUN. */
    private static SourceProgram with(
            SourceProgram program, List<SourceItem> items, List<SourceStatement> statements) {
        return new SourceProgram(
                program.name(),
                program.emptyData(),
                items,
                statements.isEmpty() ? List.of(new Stop(true, List.of())) : statements,
                program.openingLooks(),
                program.procedureLooks(),
                program.linesAtEnd());
    }
}

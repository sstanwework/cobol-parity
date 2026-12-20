package cobolparity.oracle.fuzz;

import cobolparity.oracle.generator.SourceLoop;
import cobolparity.oracle.generator.SourceProcedure;
import cobolparity.oracle.generator.SourceProcedure.Name;
import cobolparity.oracle.generator.SourceProgram;
import cobolparity.oracle.generator.SourceStatement;
import cobolparity.oracle.generator.SourceStatement.GoTo;
import cobolparity.oracle.generator.SourceStatement.InlinePerform;
import cobolparity.oracle.generator.SourceStatement.Perform;
import cobolparity.oracle.generator.SourceStatement.Stop;
import cobolparity.oracle.generator.Statements;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;

/** The ways to get along with fewer paragraphs and sections. */
final class SimplerProcedures {
    private SimplerProcedures() {}

    /**
     * Without some paragraphs, first together with their statements and then without their headers only. After that,
     * with what a PERFORM runs in its place, and with a paragraph in the place of a section. The first one is a STOP
     * RUN and nothing else.
     */
    static List<SourceProgram> fewer(SourceProgram program) {
        List<SourceProcedure> procedures = program.procedures();
        List<SourceProgram> candidates = new ArrayList<>();
        if (!procedures.isEmpty()) {
            candidates.add(program.withStatements(List.of(new Stop(true, List.of()))).withProcedures(List.of()));
        }
        for (Part part : Part.allOf(procedures.size())) {
            List<SourceProcedure> rest = part.removedFrom(procedures);
            if (!rest.isEmpty() || !program.statements().isEmpty()) {
                candidates.add(withoutLostNames(program.withProcedures(rest)));
            }
        }
        for (Part part : Part.allOf(procedures.size())) {
            candidates.add(withoutLostNames(withoutHeaders(program, part)));
        }
        candidates.addAll(withRangesInPlace(program));
        for (int i = 0; i < procedures.size(); i++) {
            SourceProcedure old = procedures.get(i);
            SourceProcedure paragraph =
                    new SourceProcedure(old.name(), false, old.statements(), old.looks());
            candidates.add(withoutLostNames(
                    program.withProcedures(SimplerFormulas.with(procedures, i, paragraph))));
        }
        return candidates;
    }

    /** The statements behind each of these headers go to the end of those in front of it. */
    private static SourceProgram withoutHeaders(SourceProgram program, Part part) {
        List<SourceStatement> first = new ArrayList<>(program.statements());
        List<SourceProcedure> rest = new ArrayList<>(program.procedures().subList(0, part.from()));
        List<SourceStatement> behind = new ArrayList<>(rest.isEmpty() ? first : rest.getLast().statements());
        program.procedures().subList(part.from(), part.to()).forEach(old -> behind.addAll(old.statements()));
        if (rest.isEmpty()) {
            first = behind;
        } else {
            rest.set(rest.size() - 1, rest.getLast().withStatements(behind));
        }
        rest.addAll(program.procedures().subList(part.to(), program.procedures().size()));
        boolean nothingLeft = first.isEmpty() && rest.isEmpty();
        return nothingLeft ? program : program.withStatements(first).withProcedures(rest);
    }

    /** One program for each PERFORM, with the statements that it runs in its place and no longer where they were. */
    private static List<SourceProgram> withRangesInPlace(SourceProgram program) {
        List<Perform> performs = new ArrayList<>();
        Statements.visit(program.allStatements(), statement -> {
            if (statement instanceof Perform perform) {
                performs.add(perform);
            }
        });
        List<SourceProgram> candidates = new ArrayList<>();
        for (Perform perform : performs) {
            Optional<Part> range = range(program, perform);
            List<SourceStatement> body = range.stream()
                    .flatMap(part -> program.procedures().subList(part.from(), part.to()).stream())
                    .flatMap(procedure -> procedure.statements().stream())
                    .toList();
            List<SourceProcedure> rest =
                    range.map(part -> part.removedFrom(program.procedures())).orElse(program.procedures());
            boolean somethingLeft = !rest.isEmpty() || !program.statements().isEmpty();
            if (!body.isEmpty() && somethingLeft) {
                candidates.add(withoutLostNames(
                        program.withProcedures(rest).withEachList(list -> inPlace(list, perform, body))));
            }
        }
        return candidates;
    }

    /** The procedures that a PERFORM names, from the first to the last one, if they are there in this order. */
    private static Optional<Part> range(SourceProgram program, Perform perform) {
        int first = indexOf(program.procedures(), perform.first());
        int last = indexOf(program.procedures(), perform.last().orElse(perform.first()));
        if (last >= 0 && program.procedures().get(last).isSection()) {
            while (last + 1 < program.procedures().size() && !program.procedures().get(last + 1).isSection()) {
                last++;
            }
        }
        return first < 0 || last < first ? Optional.empty() : Optional.of(new Part(first, last + 1));
    }

    /** The first one that the name can mean, or -1. */
    private static int indexOf(List<SourceProcedure> procedures, Name name) {
        String section = "";
        for (int i = 0; i < procedures.size(); i++) {
            SourceProcedure procedure = procedures.get(i);
            section = procedure.isSection() ? procedure.name() : section;
            boolean rightPlace = name.qualifier().isEmpty() || !procedure.isSection() && section.equals(name.section());
            if (procedure.name().equals(name.name()) && rightPlace) {
                return i;
            }
        }
        return -1;
    }

    /** With the body wherever this very PERFORM stands, and inside of an inline one if it has a loop. */
    private static List<SourceStatement> inPlace(
            List<SourceStatement> list, Perform perform, List<SourceStatement> body) {
        List<SourceStatement> changed = new ArrayList<>();
        for (SourceStatement statement : list) {
            if (statement != perform) {
                List<List<SourceStatement>> bodies = statement.bodies().stream()
                        .map(inner -> inPlace(inner, perform, body))
                        .toList();
                changed.add(statement.withBodies(bodies));
            } else if (perform.loop() instanceof SourceLoop.Once) {
                changed.addAll(body);
            } else {
                changed.add(new InlinePerform(perform.loop(), body, perform.period(), List.of()));
            }
        }
        return changed;
    }

    /** Without what names a paragraph or section that is no longer there. */
    private static SourceProgram withoutLostNames(SourceProgram program) {
        return program.withEachList(list -> Simplifications.neverNothing(
                program, Statements.changed(list, statement -> withoutLostNames(program, statement))));
    }

    private static Optional<? extends SourceStatement> withoutLostNames(
            SourceProgram program, SourceStatement statement) {
        return switch (statement) {
            case Perform perform -> {
                Optional<Name> first = found(program, perform.first());
                Optional<Name> last = perform.last().flatMap(name -> found(program, name));
                yield first.or(() -> last).map(name ->
                        perform.withRange(name, first.isPresent() ? last : Optional.empty()));
            }
            case GoTo jump -> {
                List<Name> targets = jump.targets().stream()
                        .flatMap(target -> found(program, target).stream())
                        .toList();
                yield targets.isEmpty() ? Optional.empty() : Optional.of(jump.withTargets(targets));
            }
            default -> Optional.of(statement);
        };
    }

    /** The name as it is, or without its section if only that is gone. */
    private static Optional<Name> found(SourceProgram program, Name name) {
        return List.of(name, new Name(name.name(), "")).stream()
                .filter(one -> indexOf(program.procedures(), one) >= 0)
                .findFirst();
    }

    /** With a short name wherever an old one stands: all at once, and then each one alone. */
    static List<SourceProgram> withShorterNames(SourceProgram program, List<String> taken) {
        List<String> names = program.procedures().stream().map(SourceProcedure::name).distinct().toList();
        List<SourceProgram> candidates = new ArrayList<>();
        SourceProgram allRenamed = program;
        for (int i = 0; i < names.size(); i++) {
            String old = names.get(i);
            String shorter = "P" + (i + 1);
            if (!names.contains(shorter) && !taken.contains(shorter)) {
                allRenamed = renamed(allRenamed, old, shorter);
                candidates.add(renamed(program, old, shorter));
            }
        }
        candidates.addFirst(allRenamed);
        return candidates;
    }

    private static SourceProgram renamed(SourceProgram program, String old, String shorter) {
        UnaryOperator<Name> rename = name -> new Name(
                name.name().equals(old) ? shorter : name.name(),
                name.section().equals(old) ? "OF " + shorter : name.qualifier());
        return program.withProcedures(program.procedures().stream()
                        .map(one -> one.name().equals(old) ? one.withName(shorter) : one)
                        .toList())
                .withChangedStatements(statement -> Optional.of(switch (statement) {
                    case Perform perform ->
                        perform.withRange(rename.apply(perform.first()), perform.last().map(rename));
                    case GoTo jump -> jump.withTargets(jump.targets().stream().map(rename).toList());
                    default -> statement;
                }));
    }
}

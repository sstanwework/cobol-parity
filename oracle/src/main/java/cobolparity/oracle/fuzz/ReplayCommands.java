package cobolparity.oracle.fuzz;

import cobolparity.oracle.generator.ProgramGenerator;

/** The commands to repeat something, run from the repository root. */
public final class ReplayCommands {
    private ReplayCommands() {}

    /** Compares the program of a seed again. */
    static String replay(long seed, int size) {
        return commandLine("replay " + options(seed, size));
    }

    /** Reduces the program of a seed. */
    static String shrink(long seed, int size) {
        return commandLine("shrink " + options(seed, size));
    }

    /** Runs the command line with these arguments on the system this JVM runs on. */
    public static String commandLine(String arguments) {
        String gradlew = System.getProperty("os.name").startsWith("Windows") ? ".\\gradlew" : "./gradlew";
        return gradlew + " :cli:run --args=\"" + arguments + "\"";
    }

    private static String options(long seed, int size) {
        return "--seed " + seed + (size == ProgramGenerator.DEFAULT_SIZE ? "" : " --size " + size);
    }
}

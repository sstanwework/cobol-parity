package cobolparity.oracle.fuzz;

import cobolparity.oracle.generator.Recipe;

/** The commands to repeat something, run from the repository root. */
public final class ReplayCommands {
    private ReplayCommands() {}

    /** Compares the program of a seed again. */
    static String replay(long seed, Recipe recipe) {
        return commandLine("replay --seed " + seed + recipe.options());
    }

    /** Reduces the program of a seed. */
    static String shrink(long seed, Recipe recipe) {
        return commandLine("shrink --seed " + seed + recipe.options());
    }

    /** Runs the command line with these arguments on the system this JVM runs on. */
    public static String commandLine(String arguments) {
        String gradlew = System.getProperty("os.name").startsWith("Windows") ? ".\\gradlew" : "./gradlew";
        return gradlew + " :cli:run --args=\"" + arguments + "\"";
    }
}

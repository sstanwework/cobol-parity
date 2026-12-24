package cobolparity.engine;

/**
 * What a run left behind, apart from its output.
 *
 * @param exitCode the exit code of the run
 * @param workingStorage the bytes of the records at the end, one record after the other in source order. A
 *     program can only show its items through DISPLAY, which does not show every byte as it is stored
 */
public record FinishedRun(int exitCode, byte[] workingStorage) {}

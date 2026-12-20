package cobolparity.oracle;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Builds and runs many programs in one call to the launcher.
 *
 * <p>The call runs {@code sh}, and its standard input is a script that holds the programs as quoted
 * here-documents. The shell copies those unchanged. The script builds the programs side by side and
 * writes one answer per program, in order. Each answer starts with the lengths of its parts, so
 * nothing in the output has to be recognised or escaped.
 */
final class Batch {
    /** Ends each here-document. A program with this line is refused. */
    private static final String END = "@@END-OF-PROGRAM@@";
    /** The exit code of timeout(1) when it stopped the command. The script uses it for too much output as well. */
    static final int STOPPED = 124;
    /** A program that writes more bytes is stopped. ulimit counts in blocks of 512. */
    private static final int MOST_OUTPUT = 32 << 20;

    private Batch() {}

    /**
     * The script for these programs. {@code compile} and {@code run} must not need quoting, and have to exit with
     * {@link #STOPPED} if they take too long.
     */
    static byte[] script(List<byte[]> sources, String compile, String run) {
        StringBuilder script = new StringBuilder(
                """
                directory=$(mktemp -d /tmp/cobol-parity.XXXXXXXXXX) || exit 1
                trap 'rm -rf "$directory"' EXIT
                cd "$directory" || exit 1
                cat > build.sh <<'@@END-OF-SCRIPT@@'
                cd "$1" || exit 1
                COMPILE > messages 2>&1 < /dev/null
                compiled=$?
                ran=0
                : > output
                if [ "$compiled" -eq 0 ]; then
                    (ulimit -f BLOCKS; RUN > output 2> /dev/null < /dev/null)
                    ran=$?
                    if [ "$(wc -c < output)" -ge BYTES ]; then
                        ran=STOPPED
                    fi
                    if [ "$ran" -eq STOPPED ]; then
                        : > output
                    fi
                fi
                {
                    echo "$compiled $ran $(wc -c < messages) $(wc -c < output)"
                    cat messages output
                } > answer
                @@END-OF-SCRIPT@@
                """
                        .replace("COMPILE", compile)
                        .replace("RUN", run)
                        .replace("BLOCKS", String.valueOf(MOST_OUTPUT / 512))
                        .replace("BYTES", String.valueOf(MOST_OUTPUT))
                        .replace("STOPPED", String.valueOf(STOPPED)));
        for (int i = 0; i < sources.size(); i++) {
            script.append("mkdir ").append(i).append("\ncat > ").append(i).append("/prog.cbl <<'").append(END)
                    .append("'\n").append(text(sources.get(i))).append(END).append('\n');
        }
        int last = sources.size() - 1;
        script.append("seq 0 ").append(last).append(" | xargs -P \"$(nproc)\" -n 1 sh build.sh || exit 1\n");
        script.append("for i in $(seq 0 ").append(last).append("); do cat \"$i/answer\" || exit 1; done\n");
        return script.toString().getBytes(StandardCharsets.US_ASCII);
    }

    /** The source as text, if a here-document can carry it. */
    private static String text(byte[] source) {
        if (source.length == 0 || source[source.length - 1] != '\n') {
            throw new IllegalArgumentException("a program in a batch must end with a line feed");
        }
        for (byte b : source) {
            if (b != '\n' && (b < ' ' || b > '~')) {
                throw new IllegalArgumentException(
                        "a program in a batch must be printable ASCII; found byte " + (b & 0xff));
            }
        }
        String text = new String(source, StandardCharsets.US_ASCII);
        if (("\n" + text).contains("\n" + END + "\n")) {
            throw new IllegalArgumentException("a program in a batch cannot have the line " + END);
        }
        return text;
    }

    /** Takes the answers apart. */
    static List<BatchResult> results(byte[] answers, int count) {
        List<BatchResult> results = new ArrayList<>();
        int position = 0;
        for (int i = 0; i < count; i++) {
            int end = position;
            while (end < answers.length && answers[end] != '\n') {
                end++;
            }
            String header = new String(answers, position, end - position, StandardCharsets.US_ASCII);
            if (end == answers.length || !header.matches("\\d+ \\d+ \\d+ \\d+")) {
                throw new OracleException("program " + i + " of a batch has no answer: [" + header + "]");
            }
            String[] numbers = header.split(" ");
            int compiled = Integer.parseInt(numbers[0]);
            int ran = Integer.parseInt(numbers[1]);
            if (compiled == STOPPED) {
                throw new OracleException("cobc did not finish with program " + i + " of a batch in time");
            }
            int messages = end + 1;
            int output = messages + Integer.parseInt(numbers[2]);
            position = output + Integer.parseInt(numbers[3]);
            if (position > answers.length) {
                throw new OracleException("the answer for program " + i + " of a batch is cut off");
            }
            boolean stopped = ran == STOPPED;
            Optional<ProgramResult> run = compiled == 0 && !stopped
                    ? Optional.of(new ProgramResult(Arrays.copyOfRange(answers, output, position), ran))
                    : Optional.empty();
            results.add(new BatchResult(
                    new String(answers, messages, output - messages, StandardCharsets.UTF_8), run, stopped));
        }
        if (position != answers.length) {
            throw new OracleException(answers.length - position + " bytes too many after the last answer of a batch");
        }
        return results;
    }
}

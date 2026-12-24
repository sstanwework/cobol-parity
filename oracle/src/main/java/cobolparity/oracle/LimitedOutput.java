package cobolparity.oracle;

import java.io.ByteArrayOutputStream;

/**
 * Keeps what our side writes, and stops the run where GnuCOBOL's side stops it: at {@link Batch#MOST_OUTPUT}
 * bytes. Both sides keep at most one byte less.
 */
public final class LimitedOutput extends ByteArrayOutputStream {

    /** Thrown by the write that would reach the limit. Nothing of that write is kept. */
    public static final class Exceeded extends RuntimeException {
        private static final long serialVersionUID = 1;

        Exceeded() {
            super("stopped at " + Batch.MOST_OUTPUT + " bytes of output, the most that one run can write");
        }
    }

    @Override
    public synchronized void write(int b) {
        write(new byte[] {(byte) b}, 0, 1);
    }

    @Override
    public synchronized void write(byte[] bytes, int offset, int length) {
        if (length >= Batch.MOST_OUTPUT - size()) {
            throw new Exceeded();
        }
        super.write(bytes, offset, length);
    }
}

package cobolparity.oracle.fuzz;

import java.io.ByteArrayOutputStream;

/** Keeps what a program writes, up to a limit. */
final class LimitedOutput extends ByteArrayOutputStream {
    /** Far more than a generated program writes. */
    static final int MOST_BYTES = 16 << 20;

    static final class Exceeded extends RuntimeException {
        private static final long serialVersionUID = 1;

        Exceeded() {
            super("stopped after " + MOST_BYTES + " bytes of output");
        }
    }

    @Override
    public synchronized void write(int b) {
        write(new byte[] {(byte) b}, 0, 1);
    }

    @Override
    public synchronized void write(byte[] bytes, int offset, int length) {
        if (length > MOST_BYTES - size()) {
            throw new Exceeded();
        }
        super.write(bytes, offset, length);
    }
}

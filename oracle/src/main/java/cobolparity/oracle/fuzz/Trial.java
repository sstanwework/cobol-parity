package cobolparity.oracle.fuzz;

import cobolparity.oracle.BatchResult;
import cobolparity.oracle.ProgramResult;
import cobolparity.oracle.generator.SourceProgram;
import java.util.Optional;

/**
 * One program on both sides.
 *
 * @param ours what cobol-parity did, or empty if it could not run the program to its end
 * @param reference GnuCOBOL's build of the program. If our side stopped the program, neither build has been made
 * @param withStorage GnuCOBOL's build of the program with its storage shown at the end
 * @param finding the first thing that is not as it should be, if there is one
 */
record Trial(
        SourceProgram program,
        Optional<Ours> ours,
        BatchResult reference,
        BatchResult withStorage,
        Optional<Finding> finding) {

    /** @param storage the bytes of the items at the end of the run */
    record Ours(ProgramResult result, byte[] storage) {}
}

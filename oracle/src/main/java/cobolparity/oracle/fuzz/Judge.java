package cobolparity.oracle.fuzz;

import cobolparity.oracle.generator.SourceProgram;
import java.util.List;
import java.util.Optional;

/** Says what is wrong with each of several programs. The shrinker only needs this much. */
interface Judge {
    /** One answer per program, in the same order. */
    List<Optional<Finding>> judge(List<SourceProgram> programs);
}

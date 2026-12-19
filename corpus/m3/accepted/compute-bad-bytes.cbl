      * COMPUTE reads every item in the general way, so it can differ
      * from an ADD or SUBTRACT that takes the shortcut for small
      * whole numbers.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-COMPUTE-BAD-BYTES.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(3)  VALUE "A12".
       01  B PIC S9(3) VALUE "  5".
       01  C PIC S9(3) VALUE "12A".
       01  X PIC S9(3).
       01  R PIC S9(9).
       PROCEDURE DIVISION.
           ADD A TO R.
           DISPLAY R.
           COMPUTE R = A.
           DISPLAY R.
           MOVE 0 TO R.
           ADD B TO R.
           DISPLAY R.
           COMPUTE R = 0 + B.
           DISPLAY R.
           COMPUTE R = C / 0.
           MOVE C TO X.
           DISPLAY R " " X.
           STOP RUN.

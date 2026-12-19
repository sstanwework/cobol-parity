      * A byte that is not a digit counts as its distance from the
      * character 0: A is 17, a space is -16. Zeros and spaces in
      * front are skipped. A number below zero wraps around in 64
      * bits.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-OPERAND-BAD-BYTES.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(3)   VALUE "A12".
       01  B PIC 9(3)   VALUE "  5".
       01  C PIC 9(3)   VALUE "12 ".
       01  D PIC 9(3)   VALUE "1 2".
       01  E PIC 9(2)V9 VALUE "1z5".
       01  F PIC S9(3)  VALUE "A1q".
       01  G PIC 9(19)  VALUE "1111111111-11111111".
       01  R PIC S9(20)V9.
       PROCEDURE DIVISION.
           ADD A 0.0 GIVING R.
           DISPLAY R.
           ADD B 0.0 GIVING R.
           DISPLAY R.
           ADD C 0.0 GIVING R.
           DISPLAY R.
           ADD D 0.0 GIVING R.
           DISPLAY R.
           ADD E 0.0 GIVING R.
           DISPLAY R.
           ADD F 0.0 GIVING R.
           DISPLAY R.
           ADD G 0.0 GIVING R.
           DISPLAY R.
           ADD 1 TO A B C.
           DISPLAY A " " B " " C.
           STOP RUN.

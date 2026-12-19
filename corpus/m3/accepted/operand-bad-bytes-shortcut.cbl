      * ADD and SUBTRACT of a whole item of up to 9 digits read it in
      * another way, unless the receiver is ROUNDED. In an unsigned
      * item, a byte that is not a digit counts as 0. In a signed one
      * it counts as its distance from the character 0, also when it
      * is a space in front.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-BAD-BYTES-SHORTCUT.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(3)   VALUE "A12".
       01  B PIC 9(3)   VALUE "1 2".
       01  C PIC S9(3)  VALUE "1 2".
       01  D PIC S9(3)  VALUE "  q".
       01  E PIC 9(10)  VALUE "       A12".
       01  F PIC S9(9)  VALUE "zzzzzzzzq".
       01  R PIC S9(20).
       PROCEDURE DIVISION.
           ADD A TO R.
           DISPLAY R.
           ADD A TO R ROUNDED.
           DISPLAY R.
           SUBTRACT B FROM R.
           DISPLAY R.
           ADD C TO R.
           DISPLAY R.
           ADD D TO R.
           DISPLAY R.
           ADD E TO R.
           DISPLAY R.
           SUBTRACT F FROM R.
           DISPLAY R.
           STOP RUN.

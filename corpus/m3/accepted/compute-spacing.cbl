      * Operators need no spaces around them. A hyphen is part of a
      * word, so it needs one in front, and a sign with a digit behind
      * it belongs to the number.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-COMPUTE-SPACING.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A   PIC S9(3) VALUE 7.
       01  B   PIC S9(3) VALUE 3.
       01  A-B PIC S9(3) VALUE 100.
       01  R   PIC S9(5)V99.
       PROCEDURE DIVISION.
           COMPUTE R=A+B*2.
           DISPLAY R.
           COMPUTE R=(A+B)*(A -B)/.5.
           DISPLAY R.
           COMPUTE R = A-B.
           DISPLAY R.
           COMPUTE R = A -B.
           DISPLAY R.
           COMPUTE R=-5*-B+-A.
           DISPLAY R.
           COMPUTE R=1.5*A+B*.5.
           DISPLAY R.
           COMPUTE R = A - -5 - +5.
           DISPLAY R.
           COMPUTE
               R
               =
               A
               /
               B.
           DISPLAY R.
           STOP RUN.

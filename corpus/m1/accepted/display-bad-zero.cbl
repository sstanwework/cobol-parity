      * A minus sign is left out only when every byte is the digit
      * zero. A space is enough to bring it back, even if it is shown
      * as zero.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-DISPLAY-BAD-ZERO.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9(3) VALUE "00p".
       01  B PIC S9(3) VALUE "  p".
       01  C PIC S9(3) VALUE "B0p".
       01  D PIC S9V99 VALUE "00p".
       01  E PIC S9V99 VALUE "0 p".
       01  F PIC S9V99 VALUE "0Ap".
       PROCEDURE DIVISION.
           DISPLAY "[" A "]".
           DISPLAY "[" B "]".
           DISPLAY "[" C "]".
           DISPLAY "[" D "]".
           DISPLAY "[" E "]".
           DISPLAY "[" F "]".
           STOP RUN.

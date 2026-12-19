      * With either of the two phrases, a receiver keeps its bytes
      * when the result is too large for it. Without them it gets the
      * low-order digits. Rounding can make a result too large.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-SIZE-ERROR-KEEPS.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9(2) VALUE -99.
       01  B PIC S9(2) VALUE -99.
       01  C PIC S9(2) VALUE -99.
       01  D PIC 9(2)  VALUE "7 ".
       01  E PIC 9(2)  VALUE 7.
       PROCEDURE DIVISION.
           SUBTRACT 1 FROM A ON SIZE ERROR DISPLAY "A".
           SUBTRACT 1 FROM B NOT ON SIZE ERROR DISPLAY "B".
           SUBTRACT 1 FROM C.
           DISPLAY A B C.
           ADD 99.5 GIVING D ROUNDED ON SIZE ERROR DISPLAY "D".
           DISPLAY "[" D "]".
           ADD 99.5 GIVING D ON SIZE ERROR DISPLAY "D".
           ADD 99.5 GIVING E ROUNDED.
           DISPLAY D " " E.
           STOP RUN.

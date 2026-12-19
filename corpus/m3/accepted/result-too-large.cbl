      * Without a SIZE ERROR phrase, a result with too many digits
      * loses the high-order ones and keeps its sign. Rounding can
      * make a result too large.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-RESULT-TOO-LARGE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(2)  VALUE 99.
       01  S PIC S9(2) VALUE 99.
       01  D PIC 9V9   VALUE 9.5.
       01  V PIC V99   VALUE .50.
       01  N PIC 9(12) VALUE 999999999999.
       01  M PIC 9(38)
               VALUE 99999999999999999999999999999999999999.
       PROCEDURE DIVISION.
           ADD 1 TO A D V N M.
           DISPLAY A " " D " " V " " N.
           DISPLAY M.
           ADD 250 TO A S.
           DISPLAY A " " S.
           SUBTRACT 1000 FROM S.
           DISPLAY S.
           ADD 99.5 GIVING A ROUNDED.
           DISPLAY A.
           ADD 123456789 M GIVING A S.
           DISPLAY A " " S.
           STOP RUN.

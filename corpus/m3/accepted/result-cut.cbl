      * Without ROUNDED, decimal places that do not fit are cut off.
      * Negative results are cut towards zero too.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-RESULT-CUT.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  W PIC S9(3).
       01  D PIC S9(3)V9.
       01  U PIC 9(3)V99.
       PROCEDURE DIVISION.
           ADD 1.999 GIVING W D U.
           DISPLAY W " " D " " U.
           ADD -1.999 GIVING W D U.
           DISPLAY W " " D " " U.
           ADD -0.05 GIVING W D U.
           DISPLAY W " " D " " U.
           MOVE 10 TO W.
           ADD 0.9 TO W.
           DISPLAY W.
           SUBTRACT 0.1 FROM W.
           DISPLAY W.
           STOP RUN.

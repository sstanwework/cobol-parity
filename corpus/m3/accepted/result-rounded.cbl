      * ROUNDED goes to the nearest value the receiver can hold. An
      * exact half goes away from zero. Each receiver has its own
      * ROUNDED.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-RESULT-ROUNDED.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  W PIC S9(3).
       01  D PIC S9(3)V9.
       01  V PIC V99.
       01  C PIC S9(3)V99.
       PROCEDURE DIVISION.
           ADD 2.5 GIVING W ROUNDED.
           DISPLAY W.
           ADD 3.5 GIVING W ROUNDED.
           DISPLAY W.
           ADD -2.5 GIVING W ROUNDED.
           DISPLAY W.
           ADD 2.4999 GIVING W ROUNDED.
           DISPLAY W.
           ADD -2.4999 GIVING W ROUNDED.
           DISPLAY W.
           ADD -0.4 GIVING W ROUNDED.
           DISPLAY W.
           ADD -0.5 GIVING W ROUNDED.
           DISPLAY W.
           ADD 1.255 GIVING W ROUNDED D C ROUNDED V ROUNDED.
           DISPLAY W " " D " " C " " V.
           ADD 0.045 TO D ROUNDED C V ROUNDED.
           DISPLAY D " " C " " V.
           SUBTRACT 0.005 FROM C ROUNDED.
           DISPLAY C.
           STOP RUN.

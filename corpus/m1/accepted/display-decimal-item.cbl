      * The implied decimal point is displayed when digits follow it,
      * and not when the V is at the end.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-DISPLAY-DECIMAL.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(3)V99 VALUE 1.5.
       01  B PIC V99 VALUE .5.
       01  C PIC S9V9 VALUE -1.5.
       01  D PIC SV9 VALUE -.5.
       01  E PIC 9V VALUE 5.
       01  F PIC S99V VALUE -42.
       PROCEDURE DIVISION.
           DISPLAY A.
           DISPLAY B.
           DISPLAY C.
           DISPLAY D.
           DISPLAY E.
           DISPLAY F.
           STOP RUN.

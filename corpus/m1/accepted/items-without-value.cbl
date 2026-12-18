      * An item without VALUE starts as spaces or as zero.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-WITHOUT-VALUE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC X(4).
       01  N PIC 9(4).
       01  S PIC S9(4).
       01  D PIC 9(2)V99.
       01  E PIC SV9.
       PROCEDURE DIVISION.
           DISPLAY "[" A "]".
           DISPLAY N.
           DISPLAY S.
           DISPLAY D.
           DISPLAY E.
           STOP RUN.

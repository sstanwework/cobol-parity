      * The count is read once, before the first pass. Zero and negative
      * counts run nothing. A literal can have a plus sign and zeros.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-TIMES.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  N PIC 9 VALUE 3.
       01  Z PIC 9 VALUE 0.
       01  M PIC S9 VALUE -2.
       PROCEDURE DIVISION.
           PERFORM P-1 2 TIMES.
           PERFORM P-1 +002 TIMES.
           PERFORM P-1 0 TIMES.
           DISPLAY "ITEM".
           PERFORM P-2 N TIMES.
           DISPLAY "ZERO".
           PERFORM P-1 Z TIMES.
           DISPLAY "NEGATIVE".
           PERFORM P-1 M TIMES.
           STOP RUN.
       P-1.
           DISPLAY "P-1".
       P-2.
           ADD 2 TO N.
           DISPLAY "P-2 " N.

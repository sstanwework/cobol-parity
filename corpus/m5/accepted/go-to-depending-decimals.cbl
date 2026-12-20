      * Decimal places do not count, and nothing is rounded.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-GO-TO-DEPENDING-DECIMALS.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9V9 VALUE 0.6.
       PROCEDURE DIVISION.
       P-0.
           GO TO P-1 P-2 DEPENDING ON A.
           DISPLAY "NONE FOR " A.
           GO TO P-3.
       P-1.
           DISPLAY "P-1 FOR " A.
           GO TO P-3.
       P-2.
           DISPLAY "P-2 FOR " A.
       P-3.
           ADD 0.9 TO A.
           IF A < 4 GO TO P-0.

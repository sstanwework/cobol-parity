      * The number picks one of the paragraphs. If there is none with
      * that number, the run goes on behind the statement. Decimal
      * places do not count. The same paragraph can be there twice, and
      * one is enough.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-GO-TO-DEPENDING.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9 VALUE 0.
       01  B PIC S9V9 VALUE -2.9.
       PROCEDURE DIVISION.
       P-0.
           GO TO P-1 P-2 P-1 DEPENDING ON A.
           DISPLAY "NONE FOR " A.
           GO TO P-3.
       P-1.
           DISPLAY "P-1 FOR " A.
           GO TO P-3.
       P-2.
           DISPLAY "P-2 FOR " A.
       P-3.
           ADD 1 TO A.
           IF A < 6 GO TO P-0.
       Q-0.
           GO Q-1 Q-2 DEPENDING B.
           DISPLAY "NONE FOR " B.
           GO TO Q-3.
       Q-1.
           DISPLAY "Q-1 FOR " B.
           GO TO Q-3.
       Q-2.
           DISPLAY "Q-2 FOR " B.
       Q-3.
           ADD 0.7 TO B.
           IF B < 3 GO TO Q-0.
       R-0.
           MOVE 1 TO A.
           GO TO R-1 DEPENDING ON A.
           DISPLAY "NOT SHOWN".
       R-1.
           DISPLAY "R-1".

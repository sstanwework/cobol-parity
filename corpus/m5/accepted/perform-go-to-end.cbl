      * A GO TO to the last paragraph of the range is a common way to
      * leave it early.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-GO-TO-END.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  N PIC 9 VALUE 0.
       PROCEDURE DIVISION.
           PERFORM P-1 THRU P-EXIT 3 TIMES.
           STOP RUN.
       P-1.
           ADD 1 TO N.
           IF N = 2 GO TO P-EXIT.
           DISPLAY "P-1 " N.
       P-2.
           DISPLAY "P-2 " N.
       P-EXIT.
           EXIT.

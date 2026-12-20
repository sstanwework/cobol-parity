      * The end of the range can stand in front of its start. The run
      * then goes on until it gets there, here through a GO TO.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-THRU-BACKWARDS.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  N PIC 9 VALUE 0.
       PROCEDURE DIVISION.
           PERFORM P-3 THRU P-2.
           DISPLAY "BACK".
           STOP RUN.
       P-1.
           DISPLAY "P-1".
       P-2.
           DISPLAY "P-2".
       P-3.
           DISPLAY "P-3".
       P-4.
           DISPLAY "P-4".
           ADD 1 TO N.
           IF N < 3 GO TO P-1.
           DISPLAY "NEVER HERE".

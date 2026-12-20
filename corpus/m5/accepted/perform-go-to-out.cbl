      * A GO TO out of a performed paragraph leaves the PERFORM open.
      * When the run gets to the end of the paragraph later, it still
      * goes back.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-GO-TO-OUT.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  N PIC 9 VALUE 0.
       PROCEDURE DIVISION.
           PERFORM P-1.
           DISPLAY "BACK " N.
           IF N = 2
               STOP RUN.
       P-1.
           ADD 1 TO N.
           DISPLAY "P-1 " N.
           IF N = 1 GO TO P-3.
       P-2.
           DISPLAY "P-2".
       P-3.
           DISPLAY "P-3".
           GO TO P-1.

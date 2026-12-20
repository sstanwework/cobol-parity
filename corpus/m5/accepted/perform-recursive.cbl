      * A paragraph can perform itself. Every PERFORM goes back to its
      * own place.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-RECURSIVE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  N PIC 9 VALUE 0.
       PROCEDURE DIVISION.
           PERFORM P-1.
           DISPLAY "BACK " N.
           STOP RUN.
       P-1.
           ADD 1 TO N.
           DISPLAY "DOWN " N.
           IF N < 4 PERFORM P-1.
           DISPLAY "UP " N.
           SUBTRACT 1 FROM N.

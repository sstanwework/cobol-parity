      * The start is read once and the step before each pass but the
      * first. A change of the item itself counts as well.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-VARYING-CHANGED.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  I PIC 99.
       01  A PIC 99 VALUE 1.
       01  B PIC 99 VALUE 1.
       PROCEDURE DIVISION.
           PERFORM P-1 VARYING I FROM A BY B UNTIL I > 20.
           DISPLAY "BACK " I " " A " " B.
           MOVE 1 TO I.
           PERFORM P-2 VARYING I FROM I BY I UNTIL I > 20.
           DISPLAY "BACK " I.
           STOP RUN.
       P-1.
           DISPLAY "P-1 " I " " B.
           ADD 5 TO A.
           ADD 1 TO B.
       P-2.
           DISPLAY "P-2 " I.
           ADD 1 TO I.

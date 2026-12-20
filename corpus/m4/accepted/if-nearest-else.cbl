      * An ELSE belongs to the last IF that has none yet, whatever the
      * lines look like.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-IF-NEAREST-ELSE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9 VALUE 1.
       01  B PIC 9 VALUE 2.
       PROCEDURE DIVISION.
           IF A = 1
               IF B = 1 DISPLAY "BOTH"
           ELSE DISPLAY "A AND NOT B".
           IF A = 2
               IF B = 1 DISPLAY "BOTH"
           ELSE DISPLAY "NOT SHOWN".
           IF A = 2
               IF B = 1 DISPLAY "BOTH" END-IF
           ELSE DISPLAY "NOT A".
           IF A = 1
               IF B = 1 DISPLAY "BOTH" ELSE DISPLAY "A" END-IF
           ELSE DISPLAY "NOT A".
           STOP RUN.

      * ELSE, END-IF and THEN can be left out. A condition that is
      * false without an ELSE does nothing.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-IF-ELSE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(3) VALUE 5.
       PROCEDURE DIVISION.
           IF A = 5 THEN DISPLAY "ONE" ELSE DISPLAY "TWO" END-IF.
           IF A = 6 DISPLAY "ONE" ELSE DISPLAY "TWO" END-IF.
           IF A = 6 DISPLAY "NOTHING" END-IF.
           IF A = 5
               DISPLAY "FIRST"
               ADD 1 TO A
               DISPLAY A
           END-IF
           DISPLAY "NEXT".
           IF A = 5 DISPLAY "FIVE"
           ELSE IF A = 6 DISPLAY "SIX"
           ELSE IF A = 7 DISPLAY "SEVEN"
           ELSE DISPLAY "OTHER".
           DISPLAY A.
           STOP RUN.

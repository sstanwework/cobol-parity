      * A condition name stands for a question about the item in front
      * of it: whether it has one of the values, or one between two of
      * them. The values are compared as in any other condition.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-CONDITION-NAME.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(2).
           88  SMALL VALUE 1 THRU 5.
           88  ODD   VALUES ARE 1 3 5 7 9.
           88  MIXED VALUE 0 2 THROUGH 4 8.
           88  NONE  VALUE 5 THRU 1.
       77  X PIC X(2).
           88  FIVE  VALUE "5".
           88  DIGIT VALUE ZERO THRU "9".
           88  EMPTY VALUE IS SPACES.
       PROCEDURE DIVISION.
           MOVE 5 TO A.
           IF SMALL DISPLAY "SMALL" ELSE DISPLAY "NOT SMALL".
           IF ODD DISPLAY "ODD" ELSE DISPLAY "NOT ODD".
           IF MIXED DISPLAY "MIXED" ELSE DISPLAY "NOT MIXED".
           IF NONE DISPLAY "NONE" ELSE DISPLAY "NOT NONE".
           MOVE 8 TO A.
           IF SMALL DISPLAY "SMALL" ELSE DISPLAY "NOT SMALL".
           IF ODD DISPLAY "ODD" ELSE DISPLAY "NOT ODD".
           IF MIXED DISPLAY "MIXED" ELSE DISPLAY "NOT MIXED".
           MOVE 4 TO A.
           IF MIXED AND NOT ODD DISPLAY "BOTH" ELSE DISPLAY "NOT BOTH".
           IF A = 1 OR SMALL OR 2 DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           MOVE 2 TO A.
           IF A = 1 OR ODD OR 2 DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           MOVE 5 TO X.
           IF FIVE DISPLAY "FIVE" ELSE DISPLAY "NOT FIVE".
           IF DIGIT DISPLAY "DIGIT" ELSE DISPLAY "NOT DIGIT".
           IF EMPTY DISPLAY "EMPTY" ELSE DISPLAY "NOT EMPTY".
           MOVE SPACE TO X.
           IF DIGIT DISPLAY "DIGIT" ELSE DISPLAY "NOT DIGIT".
           IF EMPTY DISPLAY "EMPTY" ELSE DISPLAY "NOT EMPTY".
           STOP RUN.

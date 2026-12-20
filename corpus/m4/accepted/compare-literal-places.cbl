      * A literal behind + or - gets the decimal places of the number
      * in front of it, and keeps them for the rest of the run. That
      * also happens in a condition. The 3 in the second IF has three
      * places from then on, so A / 3 keeps three fewer. The factors
      * move those into R, and the last IF compares as many places as
      * F has.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-COMPARE-LITERAL-PLACES.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9V999  VALUE 1.
       01  R PIC 9(3).
       01  F PIC V9(38).
       PROCEDURE DIVISION.
           COMPUTE R = A / 3 * 10000000000 * 10000000000 * 10000000000
               * 10000000000 * 10.
           DISPLAY R.
           COMPUTE F = A / 3.
           IF F = A / 3 DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF A + 3 > 4 DISPLAY "GREATER" ELSE DISPLAY "NOT GREATER".
           COMPUTE R = A / 3 * 10000000000 * 10000000000 * 10000000000
               * 10000000000 * 10.
           DISPLAY R.
           IF F = A / 3 DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           STOP RUN.

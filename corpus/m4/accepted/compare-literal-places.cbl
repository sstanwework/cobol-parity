      * A literal behind + or - gets the decimal places of the number
      * in front of it, and keeps them for the rest of the run. That
      * also happens in a condition. The 3 in the IF has three places
      * from then on, so the last division keeps three fewer. The
      * factors move those into R.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-COMPARE-LITERAL-PLACES.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9V999  VALUE 1.
       01  R PIC 9(3).
       PROCEDURE DIVISION.
           COMPUTE R = A / 3 * 10000000000 * 10000000000 * 10000000000
               * 10000000000 * 10.
           DISPLAY R.
           IF A + 3 > 4 DISPLAY "GREATER" ELSE DISPLAY "NOT GREATER".
           COMPUTE R = A / 3 * 10000000000 * 10000000000 * 10000000000
               * 10000000000 * 10.
           DISPLAY R.
           STOP RUN.

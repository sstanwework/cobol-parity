      * Each WHEN reads the subjects again. A is not numeric at first.
      * Comparing it with the lower end of the range repairs its sign
      * and puts a 0 in the place of the A, so the last WHEN finds a
      * number.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-EVALUATE-READS-AGAIN.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9(3).
       PROCEDURE DIVISION.
           MOVE "12A" TO A.
           EVALUATE A NUMERIC ALSO A
               WHEN TRUE ALSO ANY DISPLAY "NUMERIC AT FIRST"
               WHEN FALSE ALSO 1 THRU 5 DISPLAY "1 TO 5"
               WHEN TRUE ALSO ANY DISPLAY "NUMERIC BEHIND THE RANGE"
               WHEN OTHER DISPLAY "NOT NUMERIC"
           END-EVALUATE.
           MOVE "12A" TO A.
           EVALUATE A NUMERIC ALSO A
               WHEN FALSE ALSO 120 DISPLAY "120"
               WHEN FALSE ALSO 1 THRU 5 DISPLAY "1 TO 5"
           END-EVALUATE.
           IF A NUMERIC DISPLAY "REPAIRED" ELSE DISPLAY "AS BEFORE".
           STOP RUN.

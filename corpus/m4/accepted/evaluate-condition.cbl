      * A condition can be the subject. Then the objects are TRUE and
      * FALSE.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-EVALUATE-CONDITION.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(3) VALUE 5.
           88  IS-FIVE VALUE 5.
       PROCEDURE DIVISION.
           EVALUATE A > 5
               WHEN TRUE DISPLAY "MORE"
               WHEN FALSE DISPLAY "NOT MORE"
           END-EVALUATE.
           EVALUATE IS-FIVE
               WHEN FALSE DISPLAY "NOT FIVE"
               WHEN TRUE DISPLAY "FIVE"
           END-EVALUATE.
           EVALUATE NOT IS-FIVE OR A = 6
               WHEN TRUE DISPLAY "TRUE"
               WHEN OTHER DISPLAY "OTHER"
           END-EVALUATE.
           EVALUATE (A = 5) ALSO A NUMERIC
               WHEN FALSE ALSO ANY DISPLAY "FALSE ANY"
               WHEN TRUE ALSO TRUE DISPLAY "TRUE TRUE"
           END-EVALUATE.
           STOP RUN.

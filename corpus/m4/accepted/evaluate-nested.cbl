      * A WHEN belongs to the last EVALUATE that can still have one.
      * That is no longer so behind WHEN OTHER. An IF without END-IF
      * ends at the next WHEN.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-EVALUATE-NESTED.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9 VALUE 1.
       01  B PIC 9 VALUE 3.
       PROCEDURE DIVISION.
           EVALUATE A
               WHEN 1
                   EVALUATE B
                       WHEN 2 DISPLAY "INNER 2"
               WHEN 3 DISPLAY "INNER 3"
           END-EVALUATE.
           EVALUATE A
               WHEN 2
                   EVALUATE B
                       WHEN 2 DISPLAY "INNER 2"
                       WHEN OTHER DISPLAY "INNER OTHER"
               WHEN 1 DISPLAY "OUTER 1"
           END-EVALUATE.
           EVALUATE A
               WHEN 1
                   IF B = 1 DISPLAY "B IS 1" ELSE DISPLAY "B IS NOT 1"
               WHEN 2 DISPLAY "2"
           END-EVALUATE.
           EVALUATE A
               WHEN 1
                   ADD 9 TO B ON SIZE ERROR DISPLAY "TOO LARGE"
               WHEN OTHER DISPLAY "OTHER"
           END-EVALUATE.
           STOP RUN.

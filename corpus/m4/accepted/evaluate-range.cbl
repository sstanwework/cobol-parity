      * THRU and THROUGH give a range that includes both ends.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-EVALUATE-RANGE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(3) VALUE 5.
       01  B PIC 9(3) VALUE 4.
       01  X PIC X(2) VALUE "B".
       PROCEDURE DIVISION.
           EVALUATE A
               WHEN 1 THRU 4 DISPLAY "1 TO 4"
               WHEN 5 THRU 5 DISPLAY "ONLY 5"
           END-EVALUATE.
           EVALUATE A
               WHEN 9 THRU 1 DISPLAY "9 TO 1"
               WHEN B THROUGH B + 1 DISPLAY "B TO B + 1"
           END-EVALUATE.
           EVALUATE X
               WHEN "A" THRU "AZ" DISPLAY "A TO AZ"
               WHEN "AZ" THRU "BA" DISPLAY "AZ TO BA"
           END-EVALUATE.
           EVALUATE B
               WHEN ZERO THRU 3
               WHEN 5 THRU 999 DISPLAY "NOT 4"
               WHEN OTHER DISPLAY "4"
           END-EVALUATE.
           STOP RUN.

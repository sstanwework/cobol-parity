      * WHENs without statements between them share the statements
      * behind the last one.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-EVALUATE-STACKED-WHEN.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9 VALUE 0.
       PROCEDURE DIVISION.
           EVALUATE A
               WHEN 0
               WHEN 1 DISPLAY "0 OR 1"
               WHEN 2
               WHEN 3
               WHEN 4 DISPLAY "2 TO 4"
               WHEN OTHER DISPLAY "OTHER"
           END-EVALUATE.
           MOVE 3 TO A.
           EVALUATE A
               WHEN 0
               WHEN 1 DISPLAY "0 OR 1"
               WHEN 2
               WHEN 3
               WHEN 4 DISPLAY "2 TO 4"
               WHEN OTHER DISPLAY "OTHER"
           END-EVALUATE.
           STOP RUN.

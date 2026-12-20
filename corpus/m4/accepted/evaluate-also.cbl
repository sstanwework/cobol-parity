      * With several subjects, every object of a WHEN has to match its
      * subject. ANY matches everything.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-EVALUATE-ALSO.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9 VALUE 1.
       01  B PIC 9 VALUE 2.
       01  X PIC X VALUE "Y".
       PROCEDURE DIVISION.
           EVALUATE A ALSO B
               WHEN 1 ALSO 1 DISPLAY "1 1"
               WHEN 2 ALSO 2 DISPLAY "2 2"
               WHEN 1 ALSO 2 DISPLAY "1 2"
           END-EVALUATE.
           EVALUATE A ALSO B ALSO X
               WHEN 2 ALSO ANY ALSO "Y" DISPLAY "2 ANY Y"
               WHEN ANY ALSO NOT 2 ALSO ANY DISPLAY "ANY NOT-2 ANY"
               WHEN ANY ALSO 1 THRU 3 ALSO "Y" DISPLAY "ANY 1-3 Y"
               WHEN OTHER DISPLAY "OTHER"
           END-EVALUATE.
           EVALUATE A ALSO TRUE ALSO B = 2
               WHEN 1 ALSO X = "N" ALSO TRUE DISPLAY "FIRST"
               WHEN 1 ALSO X = "Y" ALSO FALSE DISPLAY "SECOND"
               WHEN 1 ALSO X = "Y" ALSO TRUE DISPLAY "THIRD"
           END-EVALUATE.
           EVALUATE A WHEN ANY DISPLAY "ANY" WHEN 1 DISPLAY "1".
           STOP RUN.

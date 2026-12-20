      * NOT in front of an object matches everything else. In front of
      * a range it is for the whole range.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-EVALUATE-NOT.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(3) VALUE 5.
       PROCEDURE DIVISION.
           EVALUATE A
               WHEN NOT 5 DISPLAY "NOT 5"
               WHEN NOT 4 DISPLAY "NOT 4"
           END-EVALUATE.
           EVALUATE A
               WHEN NOT 1 THRU 9 DISPLAY "NOT 1 TO 9"
               WHEN NOT 6 THRU 9 DISPLAY "NOT 6 TO 9"
           END-EVALUATE.
           MOVE 7 TO A.
           EVALUATE A
               WHEN NOT 6 THRU 9 DISPLAY "NOT 6 TO 9"
               WHEN NOT ZERO DISPLAY "NOT ZERO"
           END-EVALUATE.
           STOP RUN.

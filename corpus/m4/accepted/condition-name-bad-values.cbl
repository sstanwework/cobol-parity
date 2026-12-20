      * The values are literals like any other. One that is too long
      * for the item is never equal to it, and a negative one is not
      * equal to an unsigned item. Text beside a number is compared
      * with its digits.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-CONDITION-NAME-BAD-VALUES.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(2).
           88  TOO-LONG VALUE 100 THRU 200.
           88  UP-TO    VALUE 50 THRU 200.
           88  BELOW    VALUE -5.
           88  AS-TEXT  VALUE "07" "8".
           88  BLANK-TO VALUE SPACE THRU "06".
       PROCEDURE DIVISION.
           MOVE 99 TO A.
           IF TOO-LONG DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           IF UP-TO DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           MOVE 5 TO A.
           IF BELOW DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           IF BLANK-TO DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           MOVE 7 TO A.
           IF AS-TEXT DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           IF BLANK-TO DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           MOVE 8 TO A.
           IF AS-TEXT DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           STOP RUN.

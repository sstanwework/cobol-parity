      * Behind AND and OR the left side can be left out, and the
      * operator as well. The last comparison has them. A class or sign
      * condition in between does not count as one.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-CONDITION-ABBREVIATED.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(2).
       01  B PIC 9(2) VALUE 5.
       01  C PIC 9(2) VALUE 10.
       PROCEDURE DIVISION.
           MOVE 7 TO A.
           IF A = 6 OR 7 DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           IF A > B AND C DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           IF A > B AND < C DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           IF A = 1 OR B = 2 OR 7 DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           IF A = 1 OR B = 2 OR 5 DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           IF A + 1 = B OR 8 DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           IF A = 1 OR B + 2 DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           IF 7 = B OR A DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           IF A = 1 OR B IS ZERO OR 7
               DISPLAY "TRUE"
           ELSE
               DISPLAY "FALSE".
           IF A = 1 OR 7 AND 8 DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           STOP RUN.

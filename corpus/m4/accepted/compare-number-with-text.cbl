      * Beside a text a number is its digits. Sign and decimal point do
      * not count, and the shorter side is filled up with spaces.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-COMPARE-NUMBER-WITH-TEXT.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(3)  VALUE 5.
       01  B PIC S9(3) VALUE -5.
       01  C PIC 9V99  VALUE 1.25.
       01  X PIC X     VALUE "5".
       01  Y PIC X(3)  VALUE "005".
       01  Z PIC X(5)  VALUE "005".
       01  W PIC X(3)  VALUE "125".
       PROCEDURE DIVISION.
           IF A = X DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF A = Y DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF A = Z DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF Y = A DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF B = Y DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF C = W DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF A < X DISPLAY "LESS" ELSE DISPLAY "NOT LESS".
           IF A = "005" DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF "5  " = A DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF A > "00" DISPLAY "GREATER" ELSE DISPLAY "NOT GREATER".
           STOP RUN.

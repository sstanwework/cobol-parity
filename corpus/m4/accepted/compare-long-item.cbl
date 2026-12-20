      * An item of 20 or more digits can be compared with a text, with
      * an item of the same unsigned picture and in a class condition
      * whatever bytes it holds. As a number it can be compared when it
      * can only hold bytes that GnuCOBOL reads: the lower half of "A"
      * is 1.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-COMPARE-LONG-ITEM.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(20)  VALUE "1111111111-111111111".
       01  B PIC 9(20)  VALUE "1111111111.111111111".
       01  C PIC 9(20)  VALUE "1111111111A111111111".
       01  X PIC X(20)  VALUE "1111111111-111111111".
       01  S PIC S9(20) VALUE -1.
       PROCEDURE DIVISION.
           IF A = X DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF A < B DISPLAY "LESS" ELSE DISPLAY "NOT LESS".
           IF A NUMERIC DISPLAY "NUMERIC" ELSE DISPLAY "NOT NUMERIC".
           IF C NUMERIC DISPLAY "NUMERIC" ELSE DISPLAY "NOT NUMERIC".
           IF C = 11111111111111111111 DISPLAY "EQUAL".
           IF S < C DISPLAY "LESS" ELSE DISPLAY "NOT LESS".
           IF S = -1 DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           STOP RUN.

      * A numeric literal beside an alphanumeric item is a text: its
      * digits without the decimal point. A sign stands in front of
      * them. When the literal has as many digits as the item has
      * characters, the sign pushes the last digit out, and for an item
      * of one character it depends on the side.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-COMPARE-TEXT-WITH-NUMBER.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC X(3) VALUE "125".
       01  B PIC X(3) VALUE "-12".
       01  C PIC X(4) VALUE "-125".
       01  D PIC X    VALUE "5".
       01  E PIC X    VALUE "-".
       01  F PIC X(3) VALUE "5".
       PROCEDURE DIVISION.
           IF A = 125 DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF A = 1.25 DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF A = -125 DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF B = -125 DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF B = -12 DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF C = -125 DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF D = -5 DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF -5 = D DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF -5 = E DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF F = 5 DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF F = 005 DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF F < 50 DISPLAY "LESS" ELSE DISPLAY "NOT LESS".
           STOP RUN.

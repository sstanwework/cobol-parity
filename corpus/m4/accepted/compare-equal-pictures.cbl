      * Two unsigned items with the same digits and decimal places are
      * compared byte by byte, also when the bytes are not digits. With
      * another picture on one side, "A05" is the number 1705.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-COMPARE-EQUAL-PICTURES.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(3) VALUE "A05".
       01  B PIC 9(3) VALUE "B05".
       01  C PIC 9(3) VALUE "  5".
       01  D PIC 9(3) VALUE 5.
       01  E PIC 9(4) VALUE 1705.
       01  F PIC 9(3) VALUE "a05".
       PROCEDURE DIVISION.
           IF A < B DISPLAY "LESS" ELSE DISPLAY "NOT LESS".
           IF C = D DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF C < D DISPLAY "LESS" ELSE DISPLAY "NOT LESS".
           IF A = E DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF F > B DISPLAY "GREATER" ELSE DISPLAY "NOT GREATER".
           STOP RUN.

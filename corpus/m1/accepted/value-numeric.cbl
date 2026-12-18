      * A number is lined up at the decimal point. Digits that do
      * not fit are lost at either end, without an error.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-VALUE-NUMERIC.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(5) VALUE 42.
       01  B PIC 9(5) VALUE 123456.
       01  C PIC 9(5) VALUE 1.5.
       01  D PIC 9(3)V99 VALUE 1.5.
       01  E PIC 9(3)V99 VALUE 1.555.
       01  F PIC 9(3)V99 VALUE 1234.5.
       01  G PIC 9(3)V99 VALUE 7.
       01  H PIC V99 VALUE 3.14.
       PROCEDURE DIVISION.
           DISPLAY A.
           DISPLAY B.
           DISPLAY C.
           DISPLAY D.
           DISPLAY E.
           DISPLAY F.
           DISPLAY G.
           DISPLAY H.
           STOP RUN.

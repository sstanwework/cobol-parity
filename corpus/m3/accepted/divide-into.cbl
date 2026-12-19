      * DIVIDE INTO changes each receiver. The operand is read again
      * for each one.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-DIVIDE-INTO.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9(3)V9 VALUE 100.
       01  B PIC S9(3)   VALUE -7.
       01  C PIC 9(3)V99 VALUE 100.
       PROCEDURE DIVISION.
           DIVIDE 8 INTO A C.
           DISPLAY A " " C.
           DIVIDE B INTO A C ROUNDED.
           DISPLAY A " " C.
           DIVIDE B INTO C B C.
           DISPLAY B " " C.
           DIVIDE 0.001 INTO C
               ON SIZE ERROR DISPLAY "TOO LARGE"
               NOT ON SIZE ERROR DISPLAY C
           END-DIVIDE.
           DISPLAY C.
           STOP RUN.

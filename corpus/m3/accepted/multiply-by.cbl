      * MULTIPLY changes each receiver. The product is exact before it
      * is stored. The operand is read again for each receiver.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-MULTIPLY-BY.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  RATE   PIC V999   VALUE .075.
       01  AMOUNT PIC 9(5)V99 VALUE 1234.56.
       01  A      PIC S9(5)  VALUE -3.
       01  B      PIC S9(5)  VALUE 7.
       PROCEDURE DIVISION.
           MULTIPLY 1.5 BY AMOUNT.
           DISPLAY AMOUNT.
           MULTIPLY RATE BY AMOUNT ROUNDED.
           DISPLAY AMOUNT.
           MULTIPLY A BY B A B.
           DISPLAY A " " B.
           MULTIPLY 1000 BY A
               ON SIZE ERROR DISPLAY "TOO LARGE"
               NOT ON SIZE ERROR DISPLAY A
           END-MULTIPLY.
           MULTIPLY 100000 BY A ON SIZE ERROR DISPLAY "TOO LARGE".
           DISPLAY A.
           STOP RUN.

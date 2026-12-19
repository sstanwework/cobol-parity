      * SUBTRACT takes the operand, or the sum of several operands,
      * from each receiver.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-SUBTRACT-FROM.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9(4)V9 VALUE 100.
       01  B PIC 9(3)    VALUE 30.
       01  C PIC S9V99   VALUE -1.25.
       PROCEDURE DIVISION.
           SUBTRACT B FROM A.
           DISPLAY A.
           SUBTRACT 0.5 C FROM A.
           DISPLAY A.
           SUBTRACT B B B FROM A B.
           DISPLAY A " " B.
           SUBTRACT 1 FROM A B C.
           DISPLAY A " " B " " C.
           SUBTRACT -7 FROM A.
           DISPLAY A.
           STOP RUN.

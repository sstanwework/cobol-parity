      * A single operand is read again for each receiver. So when the
      * operand is a receiver too, the ones after it get its new
      * value. Several operands are added up once, before the first
      * receiver changes.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-OPERAND-READ-AGAIN.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(5)V9 VALUE 10.
       01  B PIC 9(5)   VALUE 10.
       01  C PIC 9(5)   VALUE 1.
       01  D PIC 9(5)   VALUE 1.
       PROCEDURE DIVISION.
           ADD B TO C B D.
           DISPLAY B " " C " " D.
           ADD A TO C A D.
           DISPLAY A " " C " " D.
           SUBTRACT A FROM A D.
           DISPLAY A " " D.
           ADD B C TO B C D.
           DISPLAY B " " C " " D.
           ADD B C GIVING B C.
           DISPLAY B " " C.
           STOP RUN.

      * With GIVING the receivers get the sum, and the operands keep
      * their values. TO can be left out, and one operand is enough.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-ADD-GIVING.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(3)    VALUE 120.
       01  B PIC S9(3)   VALUE -45.
       01  C PIC 9(2)V99 VALUE 10.25.
       01  R PIC S9(5).
       01  S PIC S9(5)V999.
       PROCEDURE DIVISION.
           ADD A B GIVING R.
           DISPLAY R.
           ADD A TO B GIVING R.
           DISPLAY R.
           ADD A B C GIVING R S.
           DISPLAY R " " S.
           ADD A B TO C GIVING S.
           DISPLAY S.
           ADD 1.5 TO 2 GIVING S.
           DISPLAY S.
           ADD B GIVING R.
           DISPLAY R.
           ADD R R R GIVING R.
           DISPLAY R.
           DISPLAY A " " B " " C.
           STOP RUN.

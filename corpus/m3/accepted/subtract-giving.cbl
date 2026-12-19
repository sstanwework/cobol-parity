      * With GIVING the receivers get the difference. The number after
      * FROM can be a literal.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-SUBTRACT-GIVING.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9(4)V9 VALUE 100.
       01  B PIC 9(3)    VALUE 30.
       01  R PIC S9(5)V99.
       01  S PIC 9(3).
       PROCEDURE DIVISION.
           SUBTRACT B FROM A GIVING R S.
           DISPLAY R " " S.
           SUBTRACT A FROM B GIVING R S.
           DISPLAY R " " S.
           SUBTRACT A B 0.25 FROM 1000 GIVING R.
           DISPLAY R.
           SUBTRACT 1 2 FROM 10 GIVING R.
           DISPLAY R.
           DISPLAY A " " B.
           STOP RUN.

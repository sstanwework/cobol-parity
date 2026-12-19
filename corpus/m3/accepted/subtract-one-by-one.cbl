      * Several operands are subtracted one after the other: the first
      * statement is (A - N) - 1, and no two literals meet. Added up
      * first, N and 1 would take more than 18 digits, and GnuCOBOL's
      * compiler would get them wrong.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-SUBTRACT-ONE-BY-ONE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9(3)   VALUE 7.
       01  R PIC S9(21).
       PROCEDURE DIVISION.
           SUBTRACT 99999999999999999999 1 FROM A GIVING R.
           DISPLAY R.
           SUBTRACT A 2 FROM 9999999999999999999 GIVING R.
           DISPLAY R.
           SUBTRACT 1 2 A 3 FROM 100 GIVING R.
           DISPLAY R.
           STOP RUN.

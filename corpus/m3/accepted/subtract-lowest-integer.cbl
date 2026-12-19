      * Subtracting -2147483648 adds it instead. GnuCOBOL turns the
      * number around in 32 bits, and this one has no opposite there.
      * Its neighbours are fine, and so is a calculation that does not
      * take the shortcut for small whole numbers.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-SUBTRACT-LOWEST.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9(12).
       01  B PIC S9(12).
       01  C PIC S9(12).
       01  D PIC S9(12).
       PROCEDURE DIVISION.
           SUBTRACT -2147483648 FROM A.
           SUBTRACT -2147483647 FROM B.
           SUBTRACT -2147483649 FROM C.
           SUBTRACT -2147483648 FROM D ROUNDED.
           DISPLAY A.
           DISPLAY B.
           DISPLAY C.
           DISPLAY D.
           STOP RUN.

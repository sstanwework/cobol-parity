      * The compiler works out operations on two literals, and drops
      * zeros at the end of the decimal places. 0.7 + 1.3 becomes 2,
      * and the division that follows keeps 38 places. With items the
      * sum is 2.0, and the division keeps 39.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-COMPUTE-CONSTANTS.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9V9 VALUE 0.7.
       01  B PIC 9V9 VALUE 1.3.
       01  F PIC V9(38).
       01  R PIC S9(5)V99.
       PROCEDURE DIVISION.
           COMPUTE F ROUNDED = (0.7 + 1.3) / 3.
           DISPLAY F.
           COMPUTE F ROUNDED = (A + B) / 3.
           DISPLAY F.
           COMPUTE F ROUNDED = (0.70 * 1 + 1.3) / 3.
           DISPLAY F.
           COMPUTE F ROUNDED = (- 0.7 + 2.7) / 3.
           DISPLAY F.
           COMPUTE R = 2 * 3 + 4 * 5 - 6 / 4.
           DISPLAY R.
           COMPUTE R = 7 / 2 * 2 + 1 - 10.
           DISPLAY R.
           STOP RUN.

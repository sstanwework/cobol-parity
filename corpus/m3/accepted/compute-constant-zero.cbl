      * A zero that the compiler works out keeps its decimal places, and
      * so does a zero that is written down: 2.0 / 3 keeps 39 places and
      * ends in 7. The compiler leaves 0.0 / 5 to the program, where the
      * result is a zero without places: 2 / 3 keeps 38 and ends in 6.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-COMPUTE-CONSTANT-ZERO.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9 VALUE 2.
       01  F PIC V9(38).
       PROCEDURE DIVISION.
           COMPUTE F ROUNDED = (1.5 - 1.5 + A) / 3.
           DISPLAY F.
           COMPUTE F ROUNDED = (0.0 + A) / 3.
           DISPLAY F.
           COMPUTE F ROUNDED = (0.0 / 5 + A) / 3.
           DISPLAY F.
           COMPUTE F ROUNDED = (0 / 0.5 + A) / 3.
           DISPLAY F.
           COMPUTE F ROUNDED = (0 / 5 + A) / 3.
           DISPLAY F.
           STOP RUN.

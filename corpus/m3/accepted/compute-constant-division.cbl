      * The compiler gives the dividend as many more digits as the
      * divisor has decimal places, and works the division out if it
      * comes out even. 1.00 / 0.8 is 1000 / 8, so it becomes 1.25, and
      * the next division keeps 40 places. 1.0 / 0.8 would be 100 / 8.
      * That is left to the program, and the next one keeps 76 places.
      * The last two digits are places 40 and 41.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-COMPUTE-CONST-DIVISION.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  R PIC 9(4).
       PROCEDURE DIVISION.
           COMPUTE R = 1.00 / 0.8 / 3 * 10000 *
               10000000000000000000000000000000000000.
           DISPLAY R.
           COMPUTE R = 1.0 / 0.8 / 3 * 10000 *
               10000000000000000000000000000000000000.
           DISPLAY R.
           COMPUTE R = 1 / 0.8 / 3 * 10000 *
               10000000000000000000000000000000000000.
           DISPLAY R.
           COMPUTE R = 20.7 / 1.5 / 7 * 10000 *
               10000000000000000000000000000000000000.
           DISPLAY R.
           COMPUTE R = 207 / 15 / 7 * 10000 *
               10000000000000000000000000000000000000.
           DISPLAY R.
           STOP RUN.

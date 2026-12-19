      * .2 * .2 is worked out by the compiler. The result has one digit
      * and two decimal places, and the compiler does not go on with a
      * number like that. So * .25 is left to the program. It gives
      * .0100, and the division keeps 42 places. Written as .04, the
      * number is used, and .04 * .25 becomes .01. Then it is 40 places.
      * The last two digits are places 41 and 42.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-COMPUTE-CONSTANT-SHORT.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  R PIC 9(4).
       PROCEDURE DIVISION.
           COMPUTE R = .2 * .2 * .25 / 3 * 100000 *
               10000000000000000000000000000000000000.
           DISPLAY R.
           COMPUTE R = .25 * (.2 * .2) / 3 * 100000 *
               10000000000000000000000000000000000000.
           DISPLAY R.
           COMPUTE R = .04 * .25 / 3 * 100000 *
               10000000000000000000000000000000000000.
           DISPLAY R.
           COMPUTE R = .2 * .2 * 99999999999999999999.
           DISPLAY R.
           COMPUTE R = 10 + (.02 - .05) + 1.5.
           DISPLAY R.
           STOP RUN.

      * GnuCOBOL's compiler works out .7 / .5, because 70 / 5 comes out
      * even. It then multiplies 1.4 in 64 bits, where that goes wrong.
      * It displays 1 and not 0.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-CONSTANTS-DIVIDED.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9.
       PROCEDURE DIVISION.
           COMPUTE A =
               .7 / .5 * 1000000000000000000.
           DISPLAY A.
           STOP RUN.

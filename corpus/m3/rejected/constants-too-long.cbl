      * GnuCOBOL adds two literals while it compiles, in 64 bits. It
      * does not notice that this sum does not fit, and displays
      * -09223372036854775808.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-CONSTANTS-TOO-LONG.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9(20).
       PROCEDURE DIVISION.
           ADD 99999999999999999999 1 GIVING A.
           DISPLAY A.
           STOP RUN.

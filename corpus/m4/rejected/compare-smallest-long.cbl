      * The smallest number of 64 bits. GnuCOBOL writes it into its C
      * code as -9223372036854775808LL, and the C compiler warns that
      * the number behind the minus sign is too large.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-COMPARE-SMALLEST-LONG.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9(19) VALUE -9223372036854775808.
       PROCEDURE DIVISION.
           IF -9223372036854775808 = A DISPLAY "EQUAL".
           IF A = -9223372036854775808 DISPLAY "EQUAL".
           STOP RUN.

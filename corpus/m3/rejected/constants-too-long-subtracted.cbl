      * The operands are subtracted one after the other, so GnuCOBOL's
      * compiler works out the number after FROM minus 2. In 64 bits
      * that goes wrong, and it displays 5 and not 7.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-CONSTANTS-SUBTRACTED.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9.
       PROCEDURE DIVISION.
           SUBTRACT 2 A FROM 9999999999999999999 GIVING A.
           DISPLAY A.
           STOP RUN.

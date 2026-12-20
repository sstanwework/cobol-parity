      * GnuCOBOL cannot read the hyphen in an item of 20 digits. It
      * compares the number that the last calculation has left behind,
      * so the same IF has two results.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-UNREADABLE-NUMBER-COMPARED.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(20) VALUE "1000000000000000000-".
       01  S PIC S9(4) VALUE 777.
       01  R PIC S9(4).
       PROCEDURE DIVISION.
           IF A = 777 DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           COMPUTE R = S * 1.
           IF A = 777 DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           STOP RUN.

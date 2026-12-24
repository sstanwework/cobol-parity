      * A reference modification with a negative length. GnuCOBOL takes
      * it as a huge one and reads far behind the item, which can make
      * the program crash. The run stops there.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-NEGATIVE-LENGTH.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  X PIC X(6) VALUE "ABCDEF".
       01  L PIC S9 VALUE -1.
       PROCEDURE DIVISION.
           DISPLAY X(1:L + 2).
           DISPLAY X(1:L).
           STOP RUN.

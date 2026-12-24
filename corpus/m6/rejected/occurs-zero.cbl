      * A table without occurrences. GnuCOBOL compiles it.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-OCCURS-ZERO.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  G.
           05  A PIC X VALUE "A".
           05  T PIC X OCCURS 0.
       PROCEDURE DIVISION.
           DISPLAY G.
           STOP RUN.

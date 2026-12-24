      * A numeric literal compared with a part whose length is an item.
      * GnuCOBOL compares it otherwise than with a part of a fixed
      * length, and the front end rejects it.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-COMPARE-UNKNOWN-LENGTH.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  X PIC X(4) VALUE "AB-1".
       01  I PIC 9 VALUE 3.
       01  L PIC 9 VALUE 2.
       PROCEDURE DIVISION.
           IF X(I:L) = -12
               DISPLAY "EQUAL"
           END-IF.
           STOP RUN.

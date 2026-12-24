      * A subscript whose distance from the start of the record does
      * not fit in the 32 bits that GnuCOBOL counts it in. The run
      * stops there.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-SUBSCRIPT-PAST-32-BITS.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  G.
           05  T PIC X(4) OCCURS 9 VALUE "ABCD".
       01  W PIC 9(9) VALUE 999999999.
       PROCEDURE DIVISION.
           DISPLAY T(W).
           STOP RUN.

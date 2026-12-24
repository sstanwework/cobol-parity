      * A subscript that takes bytes behind the end of the record.
      * GnuCOBOL reads memory there that it does not own, so there is
      * no result to match. The run stops at the second DISPLAY.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-SUBSCRIPT-PAST-RECORD.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  G.
           05  T PIC 9(2) OCCURS 3 VALUE 7.
       01  I PIC 9 VALUE 4.
       PROCEDURE DIVISION.
           DISPLAY T(I - 1).
           DISPLAY T(I).
           STOP RUN.

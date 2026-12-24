      * Subscript 0 of a table at the start of its record takes the
      * bytes in front of the record. The run stops there.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-SUBSCRIPT-BEFORE-RECORD.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  G.
           05  T PIC 9(2) OCCURS 3 VALUE 7.
       01  I PIC 9 VALUE 0.
       PROCEDURE DIVISION.
           DISPLAY "START".
           MOVE 5 TO T(I).
           DISPLAY G.
           STOP RUN.

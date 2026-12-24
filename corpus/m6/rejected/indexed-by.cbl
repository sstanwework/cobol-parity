      * Indexes are outside the subset.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-INDEXED-BY.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  G.
           05  T PIC X OCCURS 3 INDEXED BY I.
       PROCEDURE DIVISION.
           DISPLAY G.
           STOP RUN.

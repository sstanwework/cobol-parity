      * GnuCOBOL takes a space between a table element and its
      * subscripts, and between an item and a reference modification.
      * The front end does not.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-SUBSCRIPT-AFTER-SPACE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  G.
           05  T PIC 9(2) OCCURS 3 VALUE 7.
       PROCEDURE DIVISION.
           DISPLAY T (2).
           STOP RUN.

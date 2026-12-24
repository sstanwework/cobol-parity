      * GnuCOBOL takes any arithmetic in a subscript. The front end
      * takes an item with a literal behind + or -, nothing more.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-SUBSCRIPT-ARITHMETIC.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  G.
           05  T PIC 9(2) OCCURS 4 VALUE 7.
       01  I PIC 9 VALUE 2.
       PROCEDURE DIVISION.
           DISPLAY T(I + I).
           STOP RUN.

      * A part of a numeric item is text. A number moved to it goes in
      * from the left and is padded with spaces, as into an
      * alphanumeric item, whatever the decimal point of the item, and
      * a part moved to a number is moved as text.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-PART-OF-NUMBER.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  N PIC 9(3) VALUE 123.
       01  M PIC 9(3) VALUE 456.
       01  S PIC S9(3) VALUE -12.
       01  V PIC 9V99 VALUE 1.25.
       PROCEDURE DIVISION.
           MOVE M TO N(1:2).
           DISPLAY N.
           MOVE 5 TO N(2:2).
           DISPLAY N.
           MOVE S(2:2) TO M.
           DISPLAY M.
           MOVE 7 TO V(2:2).
           DISPLAY V.
           MOVE V(1:2) TO M.
           DISPLAY M.
           STOP RUN.

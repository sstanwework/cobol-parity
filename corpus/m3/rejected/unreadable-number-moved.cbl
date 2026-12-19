      * The same byte gets into an item through a MOVE of text and
      * from one numeric item to the next.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-UNREADABLE-MOVED.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(22).
       01  B PIC 9(21).
       01  C PIC 9(20).
       PROCEDURE DIVISION.
           MOVE "1111111111-11111111111" TO A.
           MOVE A TO B.
           MOVE B TO C.
           ADD 1 TO C.
           DISPLAY C.
           STOP RUN.

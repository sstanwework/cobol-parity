      * Level numbers from 02 to 49, written with one digit or two.
      * FILLER, and an item without a name, take bytes that nothing
      * can name. Items below a FILLER group keep their names.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-LEVELS-AND-FILLER.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       1 G.
         2 H.
            49 A PIC X VALUE "A".
            49 FILLER PIC X VALUE "-".
         2 B PIC X VALUE "B".
         2 PIC X(2) VALUE "--".
         2 FILLER.
           3 C PIC 9 VALUE 3.
           3 FILLER PIC 9.
       77  D PIC X VALUE "D".
       01  E.
           05  F PIC X(2) VALUE "EF".
       PROCEDURE DIVISION.
           DISPLAY "[" G "] [" H "] [" C "] [" D "] [" E "]".
           ADD 4 TO C.
           MOVE "X" TO A.
           DISPLAY "[" G "]".
           STOP RUN.

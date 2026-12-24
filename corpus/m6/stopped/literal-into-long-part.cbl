      * A literal moved into a reference modification longer than its
      * item. GnuCOBOL makes the literal as long as the item, and moves
      * whatever follows it in its own memory into the rest. The run
      * stops there.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-LITERAL-INTO-LONG-PART.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  G.
           05  X PIC X(4) VALUE "ABCD".
           05  Y PIC X(4) VALUE "EFGH".
       01  L PIC 9 VALUE 4.
       PROCEDURE DIVISION.
           MOVE "PQ" TO X(1:L).
           DISPLAY G.
           ADD 1 TO L.
           MOVE "PQ" TO X(1:L).
           DISPLAY G.
           STOP RUN.

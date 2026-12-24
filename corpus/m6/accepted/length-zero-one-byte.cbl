      * GnuCOBOL's compiler stores a literal into an item of one byte
      * without looking at the length of the part. A literal that is
      * not blank, moved to a part of length 0 of such an item, puts a
      * byte at the start of the part, also behind the item. A blank
      * literal, SPACE, ZERO and an item put nothing there, and a part
      * of length 0 of a longer item takes no byte at all.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-LENGTH-ZERO-ONE-BYTE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  R.
           05  B PIC X.
           05  N PIC 9.
           05  G.
               10  GX PIC X.
           05  Z PIC X(3).
       01  S PIC 9 VALUE 1.
       01  L PIC 9 VALUE 0.
       PROCEDURE DIVISION.
           MOVE "abcdef" TO R.
           MOVE "23" TO B(S:L).
           DISPLAY R.
           MOVE "abcdef" TO R.
           MOVE 12 TO B(S:L).
           DISPLAY R.
           MOVE "abcdef" TO R.
           MOVE 5 TO N(S:L).
           DISPLAY R.
           MOVE "abcdef" TO R.
           MOVE "5" TO B(S + 2:L) Z(S:L).
           DISPLAY R.
           MOVE "abcdef" TO R.
           MOVE "5" TO B(S + 1:) GX(S:L).
           DISPLAY R.
           MOVE "abcdef" TO R.
           MOVE SPACE TO B(S:L).
           MOVE ZERO TO B(S:L).
           MOVE " " TO B(S:L).
           MOVE Z TO B(S:L).
           DISPLAY R.
           STOP RUN.

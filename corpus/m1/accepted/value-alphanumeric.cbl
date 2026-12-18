      * Text in an alphanumeric item starts at the left. It is filled
      * up with spaces, or cut on the right.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-VALUE-ALPHANUMERIC.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  SHORT-TEXT PIC X(5) VALUE "AB".
       01  EXACT-TEXT PIC X(5) VALUE "ABCDE".
       01  LONG-TEXT PIC X(5) VALUE "ABCDEFGH".
       01  LEADING-SPACES PIC X(5) VALUE "  AB".
       01  EMPTY PIC X(5) VALUE "".
       01  QUOTED PIC X(5) VALUE '"A"'.
       01  CONTINUED PIC X(60) VALUE "THIS LITERAL GOES ON TO THE MARGIN
      -    " AND THEN FURTHER".
       PROCEDURE DIVISION.
           DISPLAY "[" SHORT-TEXT "]".
           DISPLAY "[" EXACT-TEXT "]".
           DISPLAY "[" LONG-TEXT "]".
           DISPLAY "[" LEADING-SPACES "]".
           DISPLAY "[" EMPTY "]".
           DISPLAY "[" QUOTED "]".
           DISPLAY "[" CONTINUED "]".
           STOP RUN.

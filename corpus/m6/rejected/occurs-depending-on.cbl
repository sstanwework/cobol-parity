      * A table of variable size is outside the subset.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-OCCURS-DEPENDING-ON.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  N PIC 9 VALUE 2.
       01  G.
           05  T PIC X OCCURS 1 TO 5 DEPENDING ON N.
       PROCEDURE DIVISION.
           DISPLAY G.
           STOP RUN.

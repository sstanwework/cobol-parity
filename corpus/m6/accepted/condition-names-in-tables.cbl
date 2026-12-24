      * A condition name of an item in a table takes the subscripts
      * of its item, behind its own name or behind its qualifiers.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-CONDITION-NAMES-IN-TABLES.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  G.
           05  U OCCURS 3.
               10  C PIC X OCCURS 2.
                   88  STAR VALUE "*".
               10  D PIC 9.
                   88  ONE VALUE 1.
                   88  SMALL VALUE 0 THRU 4 FALSE 9.
       01  I PIC 9 VALUE 3.
       PROCEDURE DIVISION.
           MOVE "AB1*D5EF7" TO G.
           IF ONE(1) DISPLAY "ONE 1".
           IF ONE OF U(I) DISPLAY "ONE 3" ELSE DISPLAY "NOT ONE 3".
           IF STAR(2 1) AND NOT STAR OF U(I I - 2) DISPLAY "STAR".
           SET ONE(I) TO TRUE.
           SET SMALL(2) TO FALSE.
           SET STAR(1 2) STAR(I 1) TO TRUE.
           DISPLAY G.
           PERFORM VARYING I FROM 1 BY 1 UNTIL I > 3
               IF SMALL(I) DISPLAY I " SMALL" ELSE DISPLAY I " BIG"
           END-PERFORM.
           STOP RUN.

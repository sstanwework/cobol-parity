      * The levels can share an item, and the condition of one level can
      * use the item of another one.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-AFTER-SAME-ITEM.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  I PIC 9.
       01  J PIC 9.
       01  N PIC 99 VALUE 0.
       PROCEDURE DIVISION.
           PERFORM P-1 VARYING I FROM 1 BY 1 UNTIL I > 6
               AFTER I FROM I BY 2 UNTIL I > 4.
           DISPLAY "BACK " I.
           PERFORM P-2 VARYING I FROM 1 BY 1 UNTIL I + J > 5
               AFTER J FROM 1 BY 1 UNTIL J > I.
           DISPLAY "BACK " I J.
           STOP RUN.
       P-1.
           ADD 1 TO N.
           DISPLAY "P-1 " I " " N.
       P-2.
           DISPLAY "P-2 " I J.

      * The item of the last AFTER moves fastest. An inner item is set
      * again behind each step of the one around it, before that one is
      * tested, so it ends with its first value.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-VARYING-AFTER.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  I PIC 9.
       01  J PIC 9.
       PROCEDURE DIVISION.
           PERFORM P-1 VARYING I FROM 1 BY 1 UNTIL I > 3
               AFTER J FROM I BY 1 UNTIL J > 3.
           DISPLAY "BACK " I J.
           MOVE 7 TO J.
           PERFORM P-1 VARYING I FROM 1 BY 1 UNTIL I > 0
               AFTER J FROM 2 BY 1 UNTIL J > 3.
           DISPLAY "BACK " I J.
           STOP RUN.
       P-1.
           DISPLAY "P-1 " I J.

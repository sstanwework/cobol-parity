      * NOT is carried out first, then AND, then OR. Parentheses change
      * that.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-CONDITION-ORDER.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9 VALUE 1.
       01  B PIC 9 VALUE 2.
       01  C PIC 9 VALUE 3.
       PROCEDURE DIVISION.
           IF A = 1 OR B = 9 AND C = 9
               DISPLAY "TRUE"
           ELSE
               DISPLAY "FALSE".
           IF (A = 1 OR B = 9) AND C = 9
               DISPLAY "TRUE"
           ELSE
               DISPLAY "FALSE".
           IF B = 9 AND C = 9 OR A = 1
               DISPLAY "TRUE"
           ELSE
               DISPLAY "FALSE".
           IF B = 9 AND (C = 9 OR A = 1)
               DISPLAY "TRUE"
           ELSE
               DISPLAY "FALSE".
           IF NOT A = 1 AND B = 9
               DISPLAY "TRUE"
           ELSE
               DISPLAY "FALSE".
           IF NOT (A = 1 AND B = 9)
               DISPLAY "TRUE"
           ELSE
               DISPLAY "FALSE".
           IF A IS POSITIVE AND NOT B IS NUMERIC OR C IS NUMERIC
               DISPLAY "TRUE"
           ELSE
               DISPLAY "FALSE".
           STOP RUN.

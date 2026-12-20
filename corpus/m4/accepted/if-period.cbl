      * A period ends every IF that is still open. Without one, the
      * statements of a branch go on.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-IF-PERIOD.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9 VALUE 1.
       PROCEDURE DIVISION.
           IF A = 2
               DISPLAY "NOT SHOWN"
               IF A = 1
                   DISPLAY "NOT SHOWN".
           DISPLAY "SHOWN".
           IF A = 2
               DISPLAY "NOT SHOWN"
               IF A = 1
                   DISPLAY "NOT SHOWN"
               END-IF
               DISPLAY "NOT SHOWN".
           DISPLAY "SHOWN TOO".
           STOP RUN.

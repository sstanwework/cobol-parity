      * AND stops at the first part that is false, and OR at the first
      * one that is true. A comparison that is not reached does not
      * repair the sign of its item. The last byte of A is no digit
      * before, and a 0 after the repair.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-CONDITION-SHORT-CIRCUIT.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9(3).
       01  B PIC 9 VALUE 1.
       PROCEDURE DIVISION.
           MOVE "12A" TO A.
           IF B = 2 AND 120 = A DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           IF A NUMERIC DISPLAY "REPAIRED" ELSE DISPLAY "AS BEFORE".
           IF B = 1 OR 120 = A DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           IF A NUMERIC DISPLAY "REPAIRED" ELSE DISPLAY "AS BEFORE".
           IF B = 1 AND 120 = A DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           IF A NUMERIC DISPLAY "REPAIRED" ELSE DISPLAY "AS BEFORE".
           MOVE "12A" TO A.
           IF B = 2 OR 120 = A DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           IF A NUMERIC DISPLAY "REPAIRED" ELSE DISPLAY "AS BEFORE".
           MOVE "12A" TO A.
           IF 120 = A OR B = 1 DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           IF A NUMERIC DISPLAY "REPAIRED" ELSE DISPLAY "AS BEFORE".
           STOP RUN.

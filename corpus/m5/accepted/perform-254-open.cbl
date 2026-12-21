      * GnuCOBOL has room for 254 PERFORMs that are open at the same
      * time. A paragraph performs itself until that many are open, and
      * each of them goes back.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-254-OPEN.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  DEPTH PIC 9(3) VALUE 0.
       01  RETURNED PIC 9(3) VALUE 0.
       PROCEDURE DIVISION.
           PERFORM DEEPER.
           DISPLAY "DEPTH " DEPTH ", RETURNED " RETURNED.
           STOP RUN.
       DEEPER.
           ADD 1 TO DEPTH.
           IF DEPTH < 254
               PERFORM DEEPER
           ELSE
               DISPLAY "DEEPEST " DEPTH
           END-IF.
           ADD 1 TO RETURNED.

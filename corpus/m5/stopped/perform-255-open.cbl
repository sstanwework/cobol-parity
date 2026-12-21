      * One PERFORM more than GnuCOBOL has room for. It does not check
      * for that, and keeps the 255th past the end of its table, so the
      * result depends on memory that GnuCOBOL does not own. The run
      * stops where the 255th would be opened, and is never compared.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-255-OPEN.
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
           IF DEPTH < 255
               PERFORM DEEPER
           ELSE
               DISPLAY "DEEPEST " DEPTH
           END-IF.
           ADD 1 TO RETURNED.

      * cobc skips PROCESS and the rest of its line, with a warning.
      * Here the header disappears, and the paragraph in front of it
      * goes on: GnuCOBOL shows FIRST and AFTER. PERFORM PROCESS does
      * not compile. The front end refuses the header.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PARAGRAPH-NAME-PROCESS.
       PROCEDURE DIVISION.
           DISPLAY "FIRST".
       PROCESS.
           DISPLAY "AFTER".

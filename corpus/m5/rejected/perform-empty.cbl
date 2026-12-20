      * An inline PERFORM without statements. GnuCOBOL warns about it.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-EMPTY.
       PROCEDURE DIVISION.
           PERFORM 2 TIMES
           END-PERFORM.
           STOP RUN.

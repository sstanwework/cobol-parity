      * NEXT SENTENCE goes on behind the next period, and not behind
      * END-IF.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-NEXT-SENTENCE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9 VALUE 5.
       PROCEDURE DIVISION.
           IF A = 5 NEXT SENTENCE ELSE DISPLAY "NOT SHOWN" END-IF
           DISPLAY "NOT SHOWN EITHER".
           DISPLAY "SHOWN".
           STOP RUN.

      * The count of PERFORM ... TIMES can be qualified. TIMES stands
      * behind the whole name, so N OF G is no paragraph of a section.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-PERFORM-COUNT-IN-A-GROUP.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  G.
           05  N PIC 9 VALUE 2.
       01  H.
           05  N PIC 9 VALUE 3.
       PROCEDURE DIVISION.
           PERFORM N OF G TIMES
               DISPLAY "G" WITH NO ADVANCING
           END-PERFORM.
           DISPLAY " ".
           PERFORM P N IN H TIMES.
           STOP RUN.
       P.
           DISPLAY "P".

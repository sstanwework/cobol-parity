      * A part whose start is a literal and whose length is an item,
      * compared with = or NOT = with a text that is longer than the
      * rest of its item. GnuCOBOL's compiler takes the part to end
      * with its item and settles the comparison: B(10:D) is never
      * equal to "AB", although D is 6 and the part holds AB. The
      * front end rejects the comparison.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-COMPARE-PART-LONGER-TEXT.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A.
           05  B PIC 9(10).
           05  C PIC 9(5).
       01  D PIC 9 VALUE 6.
       PROCEDURE DIVISION.
           MOVE "AB" TO B(10:D).
           IF B(10:D) = "AB"
               DISPLAY "EQUAL"
           ELSE
               DISPLAY "NOT EQUAL"
           END-IF.
           STOP RUN.

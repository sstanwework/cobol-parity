      * A part of an item, or reference modification.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-COMPARE-PART-OF-ITEM.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  X PIC X(4) VALUE "ABCD".
       PROCEDURE DIVISION.
           IF X(2:1) = "B" DISPLAY "EQUAL".
           STOP RUN.

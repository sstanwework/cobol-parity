      * Two texts are compared character by character, by their codes.
      * The shorter one counts as filled up with spaces.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-COMPARE-TEXTS.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC X(2) VALUE "AB".
       01  B PIC X(4) VALUE "AB".
       01  C PIC X(3) VALUE "ABC".
       01  D PIC X(3) VALUE "AB!".
       01  E PIC X(2) VALUE "ab".
       01  F PIC X(2) VALUE "9Z".
       01  G PIC X    VALUE SPACE.
       PROCEDURE DIVISION.
           IF A = B DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF A < C DISPLAY "LESS" ELSE DISPLAY "NOT LESS".
           IF D > B DISPLAY "GREATER" ELSE DISPLAY "NOT GREATER".
           IF A < E DISPLAY "LESS" ELSE DISPLAY "NOT LESS".
           IF F < A DISPLAY "LESS" ELSE DISPLAY "NOT LESS".
           IF G = "    " DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF "AB " = A DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF A = "A" DISPLAY "EQUAL" ELSE DISPLAY "NOT EQUAL".
           IF B > "AB  ~" DISPLAY "GREATER" ELSE DISPLAY "NOT GREATER".
           STOP RUN.

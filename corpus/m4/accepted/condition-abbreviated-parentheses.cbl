      * What is left out depends on which comparison was read last, and
      * parentheses change that. A = (B OR C = D) means C = B OR C = D.
      * A = (B = C) means B = C. In A = B OR (C AND D > E), the C means
      * D > C.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-CONDITION-ABBREVIATED-PARENT.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9.
       01  B PIC 9.
       01  C PIC 9.
       01  D PIC 9.
       01  E PIC 9.
       PROCEDURE DIVISION.
           MOVE 1 TO A. MOVE 1 TO B. MOVE 2 TO C. MOVE 3 TO D.
           IF A = (B OR C) DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           IF A = (B OR C = D) DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           MOVE 2 TO B.
           IF A = (B OR C = D) DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           IF A = (B = C) DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           MOVE 1 TO E.
           IF A = B OR (C AND D > E)
               DISPLAY "TRUE"
           ELSE
               DISPLAY "FALSE".
           MOVE 1 TO C. MOVE 0 TO D.
           IF A = B OR (C AND D > E)
               DISPLAY "TRUE"
           ELSE
               DISPLAY "FALSE".
           IF (A = B OR C) AND E DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           IF A NOT = (B OR C) DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           STOP RUN.

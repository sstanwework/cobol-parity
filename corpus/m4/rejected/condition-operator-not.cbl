      * GnuCOBOL compiles this and forgets the >. It looks for A = B
      * and for an A that does not equal C.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-CONDITION-OPERATOR-NOT.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9 VALUE 1.
       01  B PIC 9 VALUE 1.
       01  C PIC 9 VALUE 0.
       PROCEDURE DIVISION.
           IF A = B AND > NOT C DISPLAY "TRUE" ELSE DISPLAY "FALSE".
           STOP RUN.

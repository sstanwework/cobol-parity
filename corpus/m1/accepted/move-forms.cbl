      * Ways to write MOVE: any case, over several lines, and followed
      * by other statements in the same sentence.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-MOVE-FORMS.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC X(2) VALUE "ab".
       01  B PIC X(2).
       01  C PIC X(2).
       PROCEDURE DIVISION.
           Move a To b
           MOVE
               "cd"
             TO
               B
               C
           DISPLAY A B C MOVE A TO B MOVE B TO C DISPLAY A B C.
           MOVE 5 TO B. MOVE 1 TO C. DISPLAY B C.
           STOP RUN.

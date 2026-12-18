      * A signed item always shows its sign in front, a plus included.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-DISPLAY-SIGNED.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9(5) VALUE 42.
       01  B PIC S9(5) VALUE -42.
       01  C PIC S9(5) VALUE 0.
       01  D PIC S9 VALUE -9.
       PROCEDURE DIVISION.
           DISPLAY A.
           DISPLAY B.
           DISPLAY C.
           DISPLAY D.
           DISPLAY A B C D.
           STOP RUN.

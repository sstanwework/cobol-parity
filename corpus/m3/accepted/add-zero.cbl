      * Adding the whole number 0 does nothing at all. Bytes that are
      * not digits stay, and so does a negative zero. Adding 0.0 goes
      * through a calculation and stores a clean number.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-ADD-ZERO.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(3)  VALUE "  4".
       01  B PIC 9(3)  VALUE "  4".
       01  C PIC S9(3) VALUE "00p".
       01  D PIC S9(3) VALUE "00p".
       01  Z PIC 9     VALUE 0.
       PROCEDURE DIVISION.
           ADD 0 TO A C.
           ADD Z TO A C.
           SUBTRACT 0 FROM A.
           ADD 1 -1 TO A C.
           DISPLAY "[" A "] " C.
           ADD 0.0 TO B D.
           DISPLAY "[" B "] " D.
           SUBTRACT Z FROM A ROUNDED.
           DISPLAY "[" A "]".
           STOP RUN.

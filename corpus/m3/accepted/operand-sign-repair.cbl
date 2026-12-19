      * Reading a signed item for a calculation repairs a last byte
      * that can be no digit, as DISPLAY does. Adding 0 does not read
      * the receiver.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-OPERAND-REPAIR.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC S9(3) VALUE "12A".
       01  B PIC S9(3) VALUE "12A".
       01  C PIC S9(3) VALUE "12A".
       01  X PIC S9(3).
       01  R PIC S9(5).
       PROCEDURE DIVISION.
           ADD A 1 GIVING R.
           MOVE A TO X.
           DISPLAY R " " X.
           ADD B TO R.
           MOVE B TO X.
           DISPLAY R " " X.
           ADD 0 TO C.
           MOVE C TO R.
           DISPLAY R.
           STOP RUN.

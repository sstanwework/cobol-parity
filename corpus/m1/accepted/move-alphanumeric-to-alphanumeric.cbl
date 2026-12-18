      * Text starts at the left. It is filled up with spaces, or cut
      * on the right.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M1-MOVE-X-TO-X.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  S1 PIC X(3) VALUE "ABC".
       01  S2 PIC X(3) VALUE " A ".
       01  S3 PIC X(3) VALUE "A".
       01  R1 PIC X.
       01  R2 PIC X(3).
       01  R3 PIC X(6).
       PROCEDURE DIVISION.
           MOVE S1 TO R1 R2 R3.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]".
           MOVE S2 TO R1 R2 R3.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]".
           MOVE S3 TO R1 R2 R3.
           DISPLAY "[" R1 "]" "[" R2 "]" "[" R3 "]".
           STOP RUN.

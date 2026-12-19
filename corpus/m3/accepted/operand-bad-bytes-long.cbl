      * In a number of 20 or more digits only the lower half of a
      * byte counts: A is 1, and a space is 0. Zeros and spaces in
      * front do not count towards the 20.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M3-BAD-BYTES-LONG.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(20)  VALUE "11111A11111111111111".
       01  B PIC 9(20)  VALUE "1111111111 111111111".
       01  C PIC 9(20)  VALUE " 1111A11111111111111".
       01  D PIC S9(21) VALUE "1111111111111111111Cu".
       01  R PIC S9(22).
       PROCEDURE DIVISION.
           ADD A GIVING R.
           DISPLAY R.
           ADD B GIVING R.
           DISPLAY R.
           ADD C GIVING R.
           DISPLAY R.
           ADD D GIVING R.
           DISPLAY R.
           ADD 1 TO A B.
           DISPLAY A " " B.
           STOP RUN.

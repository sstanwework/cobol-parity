      * Parts of text, numbers, groups and table elements, with starts
      * and lengths of every form. A part is text: it can be moved to,
      * compared and tested like an alphanumeric item. A length of 0
      * takes no byte: DISPLAY shows nothing, MOVE to it changes
      * nothing, and as a sender it counts as spaces.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-REFERENCE-MODIFICATION-FORMS.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  X PIC X(6) VALUE "ABCDEF".
       01  N PIC S9(3) VALUE -12.
       01  V PIC S9V9 VALUE -1.5.
       01  G.
           05  A PIC X(2) VALUE "GH".
           05  B PIC 9(2) VALUE 34.
           05  T PIC X(2) OCCURS 2 VALUE "TU".
       01  I PIC 9 VALUE 2.
       01  L PIC 9 VALUE 3.
       01  Z PIC 9 VALUE 0.
       01  Q PIC 9(3) VALUE 5.
       PROCEDURE DIVISION.
           DISPLAY X(2:3) " " X(I:) " " X(I:L) " " X(I + 1:L - 1) " "
               X(5:) " " X(+1:+2).
           DISPLAY N(1:2) " " N(3:1) " " V(1:2) " " G(3:4) " "
               T(2)(2:1) " " B(I:1) " " T(I)(I - 1:I).
           DISPLAY "[" X(1:Z) "][" X(6:Z) "]".
           MOVE "ZZ" TO X(I:2) N(1:2).
           DISPLAY X " " N.
           MOVE "7" TO V(1:1).
           DISPLAY V.
           MOVE X(1:Z) TO Q.
           MOVE "QQ" TO X(2:Z).
           DISPLAY Q " " X.
           MOVE B TO X(5:2).
           MOVE X(5:2) TO Q.
           MOVE G(1:3) TO X.
           DISPLAY Q " " X.
           MOVE 12 TO X(3:2).
           IF X(3:2) = 12 DISPLAY "TWELVE".
           IF X(I:2) = 12 DISPLAY "NOT TWELVE" ELSE DISPLAY "OTHER".
           MOVE "-1" TO X(3:2).
           IF X(3:2) = -12 DISPLAY "SIGN".
           IF X(3:2) = "-1" AND X(I:L) > "G" DISPLAY "TEXT".
           MOVE "00" TO X(I:2).
           IF X(I:L) = ZERO DISPLAY "ZEROS" ELSE DISPLAY "NOT ZEROS".
           IF X(I:2) = ZERO DISPLAY "ZEROS".
           IF X(I:2) NUMERIC AND X(1:1) ALPHABETIC DISPLAY "CLASS".
           IF G(3:2) POSITIVE AND X(I:Z) ZERO DISPLAY "SIGNS".
           INITIALIZE X(2:2).
           DISPLAY "[" X "]".
           STOP RUN.

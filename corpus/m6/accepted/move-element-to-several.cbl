      * A MOVE with several receivers copies a sender that has
      * subscripts or a reference modification before the first
      * receiver, and each receiver gets the copy. A receiver that
      * shares bytes with the sender changes nothing for the next one,
      * the sign is repaired in the copy, and the copy goes into a
      * number of the same picture as into one of another picture, so
      * a binary zero arrives as 0. With one receiver the element
      * itself is moved.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-MOVE-ELEMENT-TO-SEVERAL.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  TG.
           05  T PIC X(2) OCCURS 3.
       01  B PIC X(6).
       01  SG.
           05  S PIC S9(2) OCCURS 2.
       01  A PIC S9(3).
       01  N PIC 9(4).
       01  X PIC X.
       01  XR REDEFINES X.
           05  XE PIC 9 OCCURS 3.
       01  FG.
           05  F PIC 9.
           05  G PIC 9.
       PROCEDURE DIVISION.
           MOVE "AABBCC" TO TG.
           MOVE T(2) TO TG(2:3) B.
           DISPLAY TG " " B.
           MOVE "AABBCC" TO TG.
           MOVE TG(3:2) TO TG(2:3) B.
           DISPLAY TG " " B.
           MOVE "1:2:" TO SG.
           MOVE S(1) TO A N.
           DISPLAY SG " " A " " N.
           MOVE S(1) TO A.
           DISPLAY SG " " A.
           MOVE XE(2) TO F G.
           DISPLAY "[" FG "]".
           MOVE XE(3) TO F.
           DISPLAY "[" FG "]".
           STOP RUN.

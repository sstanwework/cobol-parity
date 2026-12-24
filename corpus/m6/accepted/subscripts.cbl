      * Subscripts of every form, in the statements that take them.
      * D(J - 3) is D(0): the bytes in front of the first element,
      * which still lie in the record.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M6-SUBSCRIPTS.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  G.
           05  T PIC 9(2) OCCURS 5.
           05  U OCCURS 3.
               10  C PIC X OCCURS 2.
               10  D PIC 9.
       01  I PIC 9 VALUE 2.
       01  J PIC S9 VALUE 3.
       01  K PIC 9(2).
       01  Q PIC 9(3).
       PROCEDURE DIVISION.
           MOVE "0102030405AB1CD2EF3" TO G.
           DISPLAY T(1) " " T(I) " " T(I + 1) " " T(I - 1) " " T(+5).
           DISPLAY T(T(2)) " " T(T(1) + 3) " " C(I 1) " " C(J I).
           DISPLAY C OF U(1 2) " " D(J) " " D OF U(I - 1) " " D(J - 3)
               " " C(1 J).
           ADD T(1) T(I) TO T(5) GIVING Q.
           DISPLAY Q.
           COMPUTE T(I) = T(I) * 2 + T(I + 1).
           DISPLAY G.
           DIVIDE 7 INTO T(5) GIVING Q REMAINDER T(1).
           DISPLAY G " " Q.
           PERFORM T(1) TIMES
               DISPLAY "X" WITH NO ADVANCING
           END-PERFORM.
           DISPLAY " ".
           PERFORM VARYING K FROM 1 BY 1 UNTIL K > 5
               DISPLAY T(K) WITH NO ADVANCING
           END-PERFORM.
           DISPLAY " ".
           PERFORM VARYING T(5) FROM 1 BY 2 UNTIL T(5) > 6
               DISPLAY T(5) WITH NO ADVANCING
           END-PERFORM.
           DISPLAY " ".
           IF T(I) > T(I + 1) DISPLAY "GREATER" ELSE DISPLAY "NOT".
           EVALUATE T(3)
               WHEN 3 DISPLAY "THREE"
               WHEN OTHER DISPLAY "OTHER"
           END-EVALUATE.
           MOVE 2 TO K.
           GO TO P-1 P-2 DEPENDING ON T(K - 1).
           DISPLAY "FELL".
       P-1.
           DISPLAY "P1".
       P-2.
           DISPLAY "P2".
           STOP RUN.

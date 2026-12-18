      * Comment lines may appear anywhere, and blank lines are ignored.
      * DISPLAY "THIS IS A COMMENT, NOT A STATEMENT".
       IDENTIFICATION DIVISION.
      / A slash in the indicator column is also a comment line;
      / it asks for a page eject in the listing.
       PROGRAM-ID. M0-COMMENT-LINES.

       PROCEDURE DIVISION.
      *    MOVE 1 TO X. DON'T "UNBALANCED
           DISPLAY "BEFORE A COMMENT".
      *    DISPLAY "SHOULD NOT APPEAR".
           DISPLAY "AFTER A COMMENT"
      * a comment between two statements of one sentence
           DISPLAY "SAME SENTENCE".

           STOP RUN.
      * A comment after the last statement.

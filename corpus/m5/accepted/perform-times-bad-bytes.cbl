      * A byte of the count that is not a digit counts as its distance
      * from the character 0. In a signed item the last byte can become
      * a zero.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PERFORM-TIMES-BAD-BYTES.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 99 VALUE "2!".
       01  B PIC 99 VALUE "0B".
       01  C PIC 99 VALUE "1 ".
       01  D PIC S99 VALUE "2!".
       01  E PIC S99 VALUE "2 ".
       01  F PIC S99 VALUE "2s".
       01  G PIC S99 VALUE "B2".
       01  N PIC 9(4) VALUE 0.
       PROCEDURE DIVISION.
           PERFORM P-1 A TIMES.
           DISPLAY A " " N.
           PERFORM P-1 B TIMES.
           DISPLAY B " " N.
           PERFORM P-1 C TIMES.
           DISPLAY C " " N.
           PERFORM P-1 D TIMES.
           DISPLAY D " " N.
           PERFORM P-1 E TIMES.
           DISPLAY E " " N.
           PERFORM P-1 F TIMES.
           DISPLAY F " " N.
           PERFORM P-1 G TIMES.
           DISPLAY G " " N.
           STOP RUN.
       P-1.
           ADD 1 TO N.

      * In an unsigned item with one to nine digits in front of its
      * point, a byte that is no digit counts as zero. In any other item
      * it counts as its distance from the character 0. A last byte of a
      * signed item that is no digit becomes zero, unless it is a space.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-GO-TO-DEPENDING-BAD-BYTES.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(3) VALUE "A 2".
       01  B PIC 9(10) VALUE "000000001(".
       01  C PIC S9(3) VALUE "01A".
       01  D PIC S9(3) VALUE "02 ".
       01  E PIC 99V99 VALUE "A1B2".
       01  F PIC 9(10) VALUE "000000001 ".
       PROCEDURE DIVISION.
           GO TO P-1 P-2 DEPENDING ON A.
       P-1.
           DISPLAY "P-1".
       P-2.
           DISPLAY "P-2".
           GO TO Q-1 Q-2 DEPENDING ON B.
           DISPLAY "NOT SHOWN".
       Q-1.
           DISPLAY "Q-1".
       Q-2.
           DISPLAY "Q-2".
           GO TO R-1 R-1 R-1 R-1 R-1 R-1 R-1 R-1 R-1 R-2 DEPENDING ON C.
           DISPLAY "NONE FOR C".
       R-1.
           DISPLAY "R-1".
       R-2.
           DISPLAY "R-2 " C.
           GO TO S-1 S-1 S-1 S-2 DEPENDING ON D.
           DISPLAY "NONE FOR D".
       S-1.
           DISPLAY "S-1".
       S-2.
           DISPLAY "S-2 " D.
           GO TO T-1 DEPENDING ON E.
           DISPLAY "NONE FOR E".
       T-1.
           DISPLAY "T-1".
           GO TO U-1 DEPENDING ON F.
           DISPLAY "NONE FOR F".
       U-1.
           DISPLAY "U-1".

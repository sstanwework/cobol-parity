      * A name means the paragraph of the own section, if it has one
      * with that name. OF and IN name the section. A name that is there
      * twice in one section is no error if nothing uses it.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M5-PROCEDURE-NAMES-IN-SECTIONS.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  N PIC 9 VALUE 0.
       PROCEDURE DIVISION.
           GO TO P-1.
       P-0.
           DISPLAY "P-0 IN FRONT".
       P-1.
           DISPLAY "P-1 IN FRONT".
           GO TO P-1 OF S-2.
       S-1 SECTION.
       P-1.
           DISPLAY "P-1 OF S-1".
           GO TO P-2.
       P-3.
       P-3.
       P-2.
           DISPLAY "P-2 OF S-1".
           GO TO P-4.
       S-2 SECTION.
       P-1.
           DISPLAY "P-1 OF S-2".
           GO TO P-2.
       P-2.
           ADD 1 TO N.
           DISPLAY "P-2 OF S-2 " N.
           IF N = 1 GO TO P-2 IN S-2.
           GO TO P-1 IN S-1.
       S-3 SECTION.
       P-4.
           DISPLAY "P-4".

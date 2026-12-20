      * With TRUE as the subject the objects are conditions, and the
      * first one that is true matches. With FALSE it is the first one
      * that is false. TRUE and FALSE can be objects too.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-EVALUATE-TRUE.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9(3) VALUE 5.
           88  IS-FIVE VALUE 5.
       01  X PIC X(3) VALUE "ABC".
       PROCEDURE DIVISION.
           EVALUATE TRUE
               WHEN A > 5 DISPLAY "MORE"
               WHEN A NOT = 5 OR 6 DISPLAY "NOT 5 OR NOT 6"
               WHEN IS-FIVE DISPLAY "FIVE"
           END-EVALUATE.
           EVALUATE TRUE
               WHEN NOT IS-FIVE DISPLAY "NOT FIVE"
               WHEN X NUMERIC DISPLAY "NUMERIC"
               WHEN A IS POSITIVE AND X ALPHABETIC DISPLAY "BOTH"
           END-EVALUATE.
           EVALUATE FALSE
               WHEN IS-FIVE DISPLAY "NOT FIVE"
               WHEN A = 5 AND X = "ABC" DISPLAY "NOT BOTH"
               WHEN NOT IS-FIVE DISPLAY "FIVE"
           END-EVALUATE.
           EVALUATE TRUE
               WHEN FALSE DISPLAY "FALSE"
               WHEN TRUE DISPLAY "TRUE"
           END-EVALUATE.
           EVALUATE FALSE
               WHEN TRUE DISPLAY "TRUE"
               WHEN FALSE DISPLAY "FALSE"
           END-EVALUATE.
           STOP RUN.

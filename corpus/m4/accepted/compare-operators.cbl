      * Every operator as a sign and in words. IS, TO and THAN can be
      * left out, and NOT turns an operator around.
       IDENTIFICATION DIVISION.
       PROGRAM-ID. M4-COMPARE-OPERATORS.
       DATA DIVISION.
       WORKING-STORAGE SECTION.
       01  A PIC 9 VALUE 3.
       01  B PIC 9 VALUE 4.
       01  C PIC 9 VALUE 3.
       PROCEDURE DIVISION.
           IF A = B DISPLAY "01".
           IF A < B DISPLAY "02".
           IF A > B DISPLAY "03".
           IF A <= B DISPLAY "04".
           IF A >= B DISPLAY "05".
           IF A <> B DISPLAY "06".
           IF A IS = B DISPLAY "07".
           IF A IS NOT = B DISPLAY "08".
           IF A NOT < B DISPLAY "09".
           IF A NOT > B DISPLAY "10".
           IF A NOT <= B DISPLAY "11".
           IF A NOT >= B DISPLAY "12".
           IF A NOT <> B DISPLAY "13".
           IF A IS EQUAL TO B DISPLAY "14".
           IF A EQUALS B DISPLAY "15".
           IF A NOT EQUAL B DISPLAY "16".
           IF A IS GREATER THAN B DISPLAY "17".
           IF A GREATER B DISPLAY "18".
           IF A IS NOT GREATER THAN B DISPLAY "19".
           IF A IS LESS THAN B DISPLAY "20".
           IF A NOT LESS B DISPLAY "21".
           IF A IS GREATER THAN OR EQUAL TO B DISPLAY "22".
           IF A NOT GREATER OR EQUAL B DISPLAY "23".
           IF A IS LESS THAN OR EQUAL TO B DISPLAY "24".
           IF A LESS OR EQUALS B DISPLAY "25".
           IF A LESS THAN OR = B DISPLAY "26".
           IF A < OR EQUAL TO B DISPLAY "27".
           IF A > OR = B DISPLAY "28".
           IF A<B DISPLAY "29".
           IF A>=2 DISPLAY "30".
           IF 3=A DISPLAY "31".
           IF A NOT IS = B DISPLAY "32".
           IF A < C DISPLAY "33".
           IF A > C DISPLAY "34".
           IF A <= C DISPLAY "35".
           IF A >= C DISPLAY "36".
           IF A NOT < C DISPLAY "37".
           IF A NOT > C DISPLAY "38".
           IF A <> C DISPLAY "39".
           STOP RUN.

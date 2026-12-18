000100* Sequence numbers in columns 1-6, ignored text from column 73.   M0COL72 
000200 IDENTIFICATION DIVISION.                                         M0COL72 
000300 PROGRAM-ID. M0-PAST-COLUMN-72.                                   M0COL72 
000350
000400 PROCEDURE DIVISION.                                              M0COL72 
000500     DISPLAY "COLUMNS 73 AND BEYOND ARE IGNORED".                 "QUOTE" 
000600     DISPLAY "THE CLOSING QUOTE OF THIS LITERAL IS IN COLUMN 72--"'IGNORED
000700     DISPLAY "A STATEMENT AFTER COLUMN 72 DOES NOTHING".          DISPLAY.
000800     DISPLAY "CONTINUED; THE TEXT IN COLUMNS 73-80 IS NOT PART    ABCDEFGH
000900-    " OF THE LITERAL".                                           M0COL72 
001000     STOP RUN                                                     . STOP. 
001100     .                                                            M0COL72 

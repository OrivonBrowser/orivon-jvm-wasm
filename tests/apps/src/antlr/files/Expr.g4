grammar Expr;
prog: stat+ ;
stat: ID '=' expr ';' ;
expr: expr ('*'|'/') expr | expr ('+'|'-') expr | INT | ID | '(' expr ')' ;
ID: [a-z][a-z0-9]* ;
INT: [0-9]+ ;
WS: [ \t\r\n]+ -> skip ;

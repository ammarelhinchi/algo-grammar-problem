grammar AlgoGrammar;

@header {
package parser;
}

options {
  language = Java;
  caseInsensitive = true;
}

// ============================================================================
// PROGRAMME
// ============================================================================
programme 
    : algorithm_declaration 
      (function_declaration | procedure_declaration)* 
      DEBUT 
      (instruction | NEWLINE)* 
      FIN 
      NEWLINE*
      (function_declaration | procedure_declaration)*
    ;

algorithm_declaration
    : ALGORITHME IDENTIFIANT NEWLINE*
    ;

// ============================================================================
// INSTRUCTIONS
// ============================================================================
instruction
    : lecture
    | ecriture
    | affectation
    | condition
    | bouclePour
    | boucleTantQue
    | boucleRepeter
    | appelModule
    | switch_statement
    | retour
    ;

// ============================================================================
// SWITCH
// ============================================================================
switch_statement
    : SELON expression NEWLINE*
      case_clause+
      else_clause?
      (FIN_SELON | FIN (WS | NEWLINE)* SELON)
    ;

case_clause
    : case_list DEUX_POINTS (instruction | NEWLINE)*
    ;

case_list
    : case_item (VIRGULE case_item)*
    ;

case_item
    : expression
    | expression DOUBLE_POINT expression
    ;

else_clause
    : SINON DEUX_POINTS (instruction | NEWLINE)*
    ;

// ============================================================================
// INSTRUCTIONS DE BASE
// ============================================================================
lecture : LIRE PARENTHESE_OUVRANTE primaryExpression PARENTHESE_FERMANTE ;

ecriture : (ECRIRE | ECRIRENL) PARENTHESE_OUVRANTE argument_ecriture (VIRGULE argument_ecriture)* PARENTHESE_FERMANTE ;

argument_ecriture : expression ;

affectation : IDENTIFIANT (LBRACKET expression RBRACKET)? FLECHE_GAUCHE expression ;

// ============================================================================
// CONDITIONS
// ============================================================================
condition
    : SI expression ALORS (NEWLINE | instruction)*
      (SINON SI expression ALORS (NEWLINE | instruction)*)*
      (SINON (NEWLINE | instruction)*)?
      (FIN_SI | FIN (WS | NEWLINE)* SI)
    ;

// ============================================================================
// BOUCLES
// ============================================================================
bouclePour
    : POUR IDENTIFIANT DE? expression A_TOKEN expression
      (PAS expression)?
      FAIRE (NEWLINE | instruction)*
      (FIN_POUR | FIN (WS | NEWLINE)* POUR)
    ;

boucleTantQue 
    : (TANT_QUE | TANT QUE) expression FAIRE (NEWLINE | instruction)* 
      (FIN_TANT_QUE | FIN TANT QUE)
    ;

boucleRepeter
    : REPETER 
      (NEWLINE | instruction)* 
      JUSQUA expression
    ;

// ============================================================================
// FONCTIONS / PROCEDURES
// ============================================================================
function_declaration
    : FONCTION IDENTIFIANT PARENTHESE_OUVRANTE parameter_list? PARENTHESE_FERMANTE (DEUX_POINTS type)? 
      NEWLINE* DEBUT (NEWLINE | instruction)* FIN NEWLINE*
    ;

procedure_declaration
    : PROCEDURE IDENTIFIANT PARENTHESE_OUVRANTE parameter_list? PARENTHESE_FERMANTE 
      NEWLINE* DEBUT (NEWLINE | instruction)* FIN NEWLINE*
    ;

parameter_list
    : parameter (VIRGULE parameter)*
    ;

parameter
    : IDENTIFIANT (DEUX_POINTS type)?
    ;

type
    : IDENTIFIANT
    ;

// ============================================================================
// APPELS
// ============================================================================
appelModule : IDENTIFIANT PARENTHESE_OUVRANTE (expression (VIRGULE expression)*)? PARENTHESE_FERMANTE ;

retour : RETOURNER expression ;

// ============================================================================
// EXPRESSIONS
// ============================================================================
expression
    : logicalOrExpression
    ;

logicalOrExpression
    : logicalAndExpression (OU logicalAndExpression)*
    ;

logicalAndExpression
    : comparisonExpression (ET comparisonExpression)*
    ;

comparisonExpression
    : additiveExpression ( 
        ( (GT | LT | GEQ | LEQ | EGAL | DIFF) additiveExpression )
        | (APPARTIENT ensemble)
      )?
    ;

additiveExpression
    : multiplicativeExpression ( (ADD | SUB) multiplicativeExpression )*
    ;

multiplicativeExpression
    : unaryExpression ( (MULT | DIV | DIV_ENTIER | MODULO) unaryExpression )*
    ;

unaryExpression
    : (SUB | NON)? primaryExpression
    ;

primaryExpression
    : IDENTIFIANT PARENTHESE_OUVRANTE expression (VIRGULE expression)* PARENTHESE_FERMANTE
    | IDENTIFIANT LBRACKET expression RBRACKET
    | IDENTIFIANT
    | literal
    | PARENTHESE_OUVRANTE expression PARENTHESE_FERMANTE
    | ensemble
    ;

literal
    : CHAINE
    | NOMBRE
    | BOOLEEN
    ;

ensemble
    : LACCOLADE expression (VIRGULE expression)* RACCOLADE
    | LBRACKET expression DOUBLE_POINT expression RBRACKET
    ;

// ============================================================================
// TOKENS
// ============================================================================

// Mots-clés
ALGORITHME :'ALGORITHME';
FIN_SI : 'FINSI';
FIN_TANT_QUE : 'FINTANTQUE';
FIN_POUR : 'FINPOUR';
FIN_SELON : 'FINSELON';
FIN : 'FIN';
DEBUT : [dD][eE][bB][uU][tT] | [dD][éÉ][bB][uU][tT];
ECRIRE : 'ECRIRE';
ECRIRENL : 'ECRIRENL';
LIRE : 'LIRE';
SI : 'SI';
ALORS : 'ALORS';
SINON : 'SINON';
SELON : 'SELON';
POUR : 'POUR';
DE : 'DE';
PAS : 'PAS';
FAIRE : 'FAIRE';
TANT_QUE : 'TANTQUE';
TANT : 'TANT';
QUE : 'QUE';
REPETER : [rR][eEéÉ][pP][eEéÉ][tT][eEéÉ][rR];
JUSQUA : [jJ][uU][sS][qQ][uU][aAàÀ];
NON : 'NON';
ET : 'ET';
OU : 'OU';
BOOLEEN : [vV][rR][aA][iI] | [fF][aA][uU][xX] | [tT][rR][uU][eE] | [fF][aA][lL][sS][eE];
FONCTION : 'FONCTION';
PROCEDURE : [pP][rR][oO][cC][eE][dD][uU][rR][eE];
RETOURNER : 'RETOURNER';

// 🔥 FIX IMPORTANT
A_TOKEN : [aAàÀ];

// Opérateurs
FLECHE_GAUCHE : '<-' | '←';
EGAL : '=';
DIFF : '≠' | '<>';
GT : '>';
LT : '<';
GEQ : '>=' | '≥';
LEQ : '<=' | '≤';
MULT : '*';
DIV : '/';
DIV_ENTIER : 'DIV';
MODULO : 'MOD';
ADD : '+';
SUB : '-';
APPARTIENT : '∈';
DOUBLE_POINT : '..';

// Délimiteurs
PARENTHESE_OUVRANTE : '(' ;
PARENTHESE_FERMANTE : ')' ;
LBRACKET : '[';
RBRACKET : ']';
LACCOLADE : '{';
RACCOLADE : '}';
DEUX_POINTS : ':' ;
VIRGULE : ',' ;
POINT : '.' -> skip;

// Commentaires
COMMENT : '#' ~[\r\n]* -> skip;
COMMENT_MULTI : '/*' .*? '*/' -> skip;

// Identifiants
IDENTIFIANT : [a-zA-Z_][a-zA-Z0-9_]*;

// Littéraux
NOMBRE : [0-9]+ ('.' [0-9]+)? ;
CHAINE : '"' (~["\r\n] | '""')* '"';

// NEWLINE
NEWLINE : '\r'? '\n';

// Espaces
WS : [ \t]+ -> channel(HIDDEN);
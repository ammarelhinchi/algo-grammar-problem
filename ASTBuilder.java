package parser;

import org.antlr.v4.runtime.tree.ParseTree;
import org.antlr.v4.runtime.tree.TerminalNode;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.TokenStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.ArrayList;

/**
 * Builder pour convertir le Parse Tree ANTLR en AST personnalisé
 */
public class ASTBuilder extends AlgoGrammarBaseListener {
    private ProgramNode currentProgram;
    private ProgramNode rootNode;
    private IfNode currentIfNode;
    private IfNode currentElseIfNode;  // Track which elseIf branch we're currently in
    private boolean inElseBranch;  // Flag to track if we're in the else branch of an if
    private java.util.List<Integer> elseIfBranchStartLines;  // Track start lines of elseIf branches for placement
    private ForNode currentForNode;
    private WhileNode currentWhileNode;
    private RepeatNode currentRepeatNode;
    private SwitchNode currentSwitchNode;
    private SwitchNode.CaseBranch currentCaseBranch;
    private FunctionNode currentFunctionNode;
    private ProcedureNode currentProcedureNode;
    
    private TokenStream tokenStream;

    public ASTBuilder(TokenStream tokenStream) {
        this.tokenStream = tokenStream;
    }

    @Override
    public void enterProgramme(AlgoGrammarParser.ProgrammeContext ctx) {
        // Le programme n'a pas de nom dans la grammaire, on utilise un nom par défaut
        rootNode = new ProgramNode(1, 1, "ProgrammePrincipal");
        currentProgram = rootNode;
        
        // Initialize elseIf branch tracking
        elseIfBranchStartLines = new java.util.ArrayList<>();
    }
    
    @Override
    public void enterAlgorithm_declaration(AlgoGrammarParser.Algorithm_declarationContext ctx) {
        if (ctx.IDENTIFIANT() != null) {
            // Save existing functions and procedures if we're replacing the root node
            List<FunctionNode> existingFunctions = new ArrayList<>();
            List<ProcedureNode> existingProcedures = new ArrayList<>();
            if (rootNode != null) {
                existingFunctions.addAll(rootNode.getFunctions());
                existingProcedures.addAll(rootNode.getProcedures());
            }
            
            rootNode = new ProgramNode(ctx.getStart().getLine(), ctx.getStart().getCharPositionInLine() + 1,
                    ctx.IDENTIFIANT().getText());
            
            // Restore existing functions and procedures in the new root node
            for (FunctionNode func : existingFunctions) {
                rootNode.addFunction(func);
            }
            for (ProcedureNode proc : existingProcedures) {
                rootNode.addProcedure(proc);
            }
            
            currentProgram = rootNode;
        }
    }
    
    @Override
    public void enterLecture(AlgoGrammarParser.LectureContext ctx) {
        int line = ctx.getStart().getLine();
        int column = ctx.getStart().getCharPositionInLine() + 1;
        
        ExpressionNode variable = parsePrimaryExpression(ctx.primaryExpression());
        ReadNode readNode = new ReadNode(line, column, variable);
        
        addCurrentInstruction(readNode);
    }
    
    @Override
    public void enterEcriture(AlgoGrammarParser.EcritureContext ctx) {
        int line = ctx.getStart().getLine();
        int column = ctx.getStart().getCharPositionInLine() + 1;
        
        String text = ctx.getStart().getText().toLowerCase();
        boolean newline = text.contains("ecrire_nl") || text.contains("écrirennl") || text.contains("ecrirenl") || text.contains("_nl");
        WriteNode writeNode = new WriteNode(line, column, newline);
        
        if (ctx.argument_ecriture() != null) {
            for (AlgoGrammarParser.Argument_ecritureContext argCtx : ctx.argument_ecriture()) {
                writeNode.addArgument(parseExpression(argCtx.expression()));
            }
        }
        
        addCurrentInstruction(writeNode);
    }
    
    @Override
    public void enterAffectation(AlgoGrammarParser.AffectationContext ctx) {
        int line = ctx.getStart().getLine();
        int column = ctx.getStart().getCharPositionInLine() + 1;
        
        ExpressionNode left;
        if (ctx.LBRACKET() != null) {
            // Accès à un tableau
            ExpressionNode arrayVar = ExpressionNode.createIdentifier(line, column, ctx.IDENTIFIANT().getText());
            ExpressionNode index = parseExpression(ctx.expression(0));
            left = ExpressionNode.createArrayAccess(line, column, arrayVar, index);
        } else {
            // Variable simple
            left = ExpressionNode.createIdentifier(line, column, ctx.IDENTIFIANT().getText());
        }
        
        int exprIndex = ctx.LBRACKET() != null ? 1 : 0;
        ExpressionNode right = parseExpression(ctx.expression(exprIndex));
        
        AssignNode assignNode = new AssignNode(line, column, left, right);
        addCurrentInstruction(assignNode);
    }
    
    @Override
    public void enterBouclePour(AlgoGrammarParser.BouclePourContext ctx) {
        int line = ctx.getStart().getLine();
        int column = ctx.getStart().getCharPositionInLine() + 1;
        
        String varName = ctx.IDENTIFIANT().getText();
        ExpressionNode start = parseExpression(ctx.expression(0));
        ExpressionNode end = parseExpression(ctx.expression(1));
        
        ForNode forNode = new ForNode(line, column, varName, start, end);
        
        if (ctx.PAS() != null) {
            forNode.setStep(parseExpression(ctx.expression(2)));
        }
        
        addCurrentInstruction(forNode);
        currentForNode = forNode;
    }
    
    @Override
    public void exitBouclePour(AlgoGrammarParser.BouclePourContext ctx) {
        currentForNode = null;
    }
    
    @Override
    public void enterBoucleTantQue(AlgoGrammarParser.BoucleTantQueContext ctx) {
        int line = ctx.getStart().getLine();
        int column = ctx.getStart().getCharPositionInLine() + 1;
        
        ExpressionNode condition = parseExpression(ctx.expression());
        WhileNode whileNode = new WhileNode(line, column, condition);
        
        addCurrentInstruction(whileNode);
        currentWhileNode = whileNode;
    }
    
    @Override
    public void exitBoucleTantQue(AlgoGrammarParser.BoucleTantQueContext ctx) {
        currentWhileNode = null;
    }
    
    @Override
    public void enterBoucleRepeter(AlgoGrammarParser.BoucleRepeterContext ctx) {
        int line = ctx.getStart().getLine();
        int column = ctx.getStart().getCharPositionInLine() + 1;
        
        RepeatNode repeatNode = new RepeatNode(line, column);
        addCurrentInstruction(repeatNode);
        currentRepeatNode = repeatNode;
    }
    
    @Override
    public void exitBoucleRepeter(AlgoGrammarParser.BoucleRepeterContext ctx) {
        currentRepeatNode.setCondition(parseExpression(ctx.expression()));
        currentRepeatNode = null;
    }
    
    @Override
    public void enterFunction_declaration(AlgoGrammarParser.Function_declarationContext ctx) {
        int line = ctx.getStart().getLine();
        int column = ctx.getStart().getCharPositionInLine() + 1;
        
        String functionName = ctx.IDENTIFIANT().getText();
        FunctionNode functionNode = new FunctionNode(line, column, functionName);
        
        // Ajouter les paramètres
        if (ctx.parameter_list() != null) {
            for (AlgoGrammarParser.ParameterContext paramCtx : ctx.parameter_list().parameter()) {
                String paramName = paramCtx.IDENTIFIANT().getText();
                String paramType = null;
                if (paramCtx.type() != null) {
                    paramType = paramCtx.type().IDENTIFIANT().getText();
                }
                functionNode.addParameter(paramName, paramType);
            }
        }
        
        // Ajouter le type de retour
        if (ctx.type() != null) {
            functionNode.setReturnType(ctx.type().IDENTIFIANT().getText());
        }
        
        // Ajouter la fonction au programme
        rootNode.addFunction(functionNode);
        currentFunctionNode = functionNode;
    }
    
    @Override
    public void exitFunction_declaration(AlgoGrammarParser.Function_declarationContext ctx) {
        currentFunctionNode = null;
    }
    
    @Override
    public void enterCondition(AlgoGrammarParser.ConditionContext ctx) {
        int line = ctx.getStart().getLine();
        int column = ctx.getStart().getCharPositionInLine() + 1;
        
        // Parse the condition
        ExpressionNode condition = parseExpression(ctx.expression(0));
        IfNode ifNode = new IfNode(line, column, condition);
        
        addCurrentInstruction(ifNode);
        currentIfNode = ifNode;
        inElseBranch = false;
        currentElseIfNode = null;
        
        // Track elseIf branches start lines and conditions
        elseIfBranchStartLines.clear();
    }
    
    @Override
    public void visitTerminal(TerminalNode node) {
        if (node.getSymbol().getType() == AlgoGrammarParser.SINON) {
            // We encountered a SINON token
            int line = node.getSymbol().getLine();
            
            // Check if next token is SI (making it SINON SI)
            TokenStream tokens = tokenStream;
            int currentIndex = node.getSymbol().getTokenIndex();
            Token nextToken = tokens.get(currentIndex + 1);
            
            if (nextToken != null && nextToken.getType() == AlgoGrammarParser.SI) {
                // SINON SI branch
                // Find the corresponding expression for this else if
                // We need to track which else if branch we're in
                // Since conditions are at indices 0 (if), 1 (else if 1), 2 (else if 2), etc.
                int elseIfIndex = elseIfBranchStartLines.size();
                AlgoGrammarParser.ConditionContext conditionCtx = (AlgoGrammarParser.ConditionContext) node.getParent().getParent();
                
                if (elseIfIndex < conditionCtx.expression().size() - 1) {
                    ExpressionNode elseIfCondition = parseExpression(conditionCtx.expression(elseIfIndex + 1));
                    IfNode elseIfNode = new IfNode(line, node.getSymbol().getCharPositionInLine() + 1, elseIfCondition);
                    currentIfNode.addElseIfBranch(elseIfNode);
                    currentElseIfNode = elseIfNode;
                    inElseBranch = false;
                    elseIfBranchStartLines.add(line);
                }
            } else {
                // SINON (else) branch
                inElseBranch = true;
                currentElseIfNode = null;
            }
        }
    }
    
    @Override
    public void exitCondition(AlgoGrammarParser.ConditionContext ctx) {
        currentIfNode = null;
        inElseBranch = false;
        currentElseIfNode = null;
        elseIfBranchStartLines.clear();
    }
    
    @Override
    public void enterProcedure_declaration(AlgoGrammarParser.Procedure_declarationContext ctx) {
        int line = ctx.getStart().getLine();
        int column = ctx.getStart().getCharPositionInLine() + 1;
        
        String procedureName = ctx.IDENTIFIANT().getText();
        ProcedureNode procedureNode = new ProcedureNode(line, column, procedureName);
        
        // Ajouter les paramètres
        if (ctx.parameter_list() != null) {
            for (AlgoGrammarParser.ParameterContext paramCtx : ctx.parameter_list().parameter()) {
                String paramName = paramCtx.IDENTIFIANT().getText();
                String paramType = null;
                if (paramCtx.type() != null) {
                    paramType = paramCtx.type().IDENTIFIANT().getText();
                }
                procedureNode.addParameter(paramName, paramType);
            }
        }
        
        // Ajouter la procédure au programme
        rootNode.addProcedure(procedureNode);
        currentProcedureNode = procedureNode;
    }
    
    @Override
    public void exitProcedure_declaration(AlgoGrammarParser.Procedure_declarationContext ctx) {
        currentProcedureNode = null;
    }
    
    @Override
    public void enterRetour(AlgoGrammarParser.RetourContext ctx) {
        int line = ctx.getStart().getLine();
        int column = ctx.getStart().getCharPositionInLine() + 1;
        
        ExpressionNode value = parseExpression(ctx.expression());
        RetourNode retourNode = new RetourNode(line, column, value);
        
        addCurrentInstruction(retourNode);
    }

    
    @Override
    public void enterAppelModule(AlgoGrammarParser.AppelModuleContext ctx) {
        int line = ctx.getStart().getLine();
        int column = ctx.getStart().getCharPositionInLine() + 1;
        
        String moduleName = ctx.IDENTIFIANT().getText();
        CallNode callNode = new CallNode(line, column, moduleName);
        
        if (ctx.expression() != null) {
            for (AlgoGrammarParser.ExpressionContext exprCtx : ctx.expression()) {
                callNode.addArgument(parseExpression(exprCtx));
            }
        }
        
        addCurrentInstruction(callNode);
    }
    
    private void addCurrentInstruction(ASTNode instruction) {
        if (currentIfNode != null) {
            if (inElseBranch) {
                currentIfNode.addElseInstruction(instruction);
            } else if (currentElseIfNode != null) {
                currentElseIfNode.addThenInstruction(instruction);
            } else {
                if (!elseIfBranchStartLines.isEmpty()) {
                    int instructionLine = instruction.getLine();
                    int branchIndex = -1;
                    for (int i = 0; i < elseIfBranchStartLines.size(); i++) {
                        int branchStartLine = elseIfBranchStartLines.get(i);
                        int nextBranchStartLine = (i + 1 < elseIfBranchStartLines.size()) 
                            ? elseIfBranchStartLines.get(i + 1) 
                            : Integer.MAX_VALUE;
                        
                        if (instructionLine >= branchStartLine && instructionLine < nextBranchStartLine) {
                            branchIndex = i;
                            break;
                        }
                    }
                    
                    if (branchIndex != -1) {
                        java.util.List<IfNode> elseIfBranches = currentIfNode.getElseIfBranches();
                        if (elseIfBranches != null && branchIndex < elseIfBranches.size()) {
                            elseIfBranches.get(branchIndex).addThenInstruction(instruction);
                            return;
                        }
                    }
                }
                
                currentIfNode.addThenInstruction(instruction);
            }
        } else if (currentForNode != null) {
            currentForNode.addBodyInstruction(instruction);
        } else if (currentWhileNode != null) {
            currentWhileNode.addBodyInstruction(instruction);
        } else if (currentRepeatNode != null) {
            currentRepeatNode.addBodyInstruction(instruction);
        } else if (currentCaseBranch != null) {
            currentCaseBranch.addInstruction(instruction);
        } else if (currentSwitchNode != null) {
            currentSwitchNode.addDefaultInstruction(instruction);
        } else if (currentFunctionNode != null) {
            currentFunctionNode.addBodyInstruction(instruction);
        } else if (currentProcedureNode != null) {
            currentProcedureNode.addBodyInstruction(instruction);
        } else {
            currentProgram.addInstruction(instruction);
        }
    }
    
    private ExpressionNode parseExpression(AlgoGrammarParser.ExpressionContext ctx) {
        if (ctx.logicalOrExpression() != null) {
            return parseLogicalOrExpression(ctx.logicalOrExpression());
        }
        return null;
    }
    
    private ExpressionNode parseLogicalOrExpression(AlgoGrammarParser.LogicalOrExpressionContext ctx) {
        if (ctx.logicalAndExpression().size() == 1) {
            return parseLogicalAndExpression(ctx.logicalAndExpression(0));
        }
        
        int line = ctx.getStart().getLine();
        int column = ctx.getStart().getCharPositionInLine() + 1;
        ExpressionNode result = parseLogicalAndExpression(ctx.logicalAndExpression(0));
        
        for (int i = 1; i < ctx.logicalAndExpression().size(); i++) {
            result = ExpressionNode.createBinaryOp(line, column, result, "ou", parseLogicalAndExpression(ctx.logicalAndExpression(i)));
        }
        
        return result;
    }
    
    private ExpressionNode parseLogicalAndExpression(AlgoGrammarParser.LogicalAndExpressionContext ctx) {
        if (ctx.comparisonExpression().size() == 1) {
            return parseComparisonExpression(ctx.comparisonExpression(0));
        }
        
        int line = ctx.getStart().getLine();
        int column = ctx.getStart().getCharPositionInLine() + 1;
        ExpressionNode result = parseComparisonExpression(ctx.comparisonExpression(0));
        
        for (int i = 1; i < ctx.comparisonExpression().size(); i++) {
            result = ExpressionNode.createBinaryOp(line, column, result, "et", parseComparisonExpression(ctx.comparisonExpression(i)));
        }
        
        return result;
    }
    
    private ExpressionNode parseComparisonExpression(AlgoGrammarParser.ComparisonExpressionContext ctx) {
        if (ctx.additiveExpression().size() == 1) {
            return parseAdditiveExpression(ctx.additiveExpression(0));
        }
        
        int line = ctx.getStart().getLine();
        int column = ctx.getStart().getCharPositionInLine() + 1;
        ExpressionNode left = parseAdditiveExpression(ctx.additiveExpression(0));
        String operator = ctx.getChild(1).getText().toLowerCase();
        ExpressionNode right = parseAdditiveExpression(ctx.additiveExpression(1));
        
        return ExpressionNode.createBinaryOp(line, column, left, operator, right);
    }
    
    private ExpressionNode parseAdditiveExpression(AlgoGrammarParser.AdditiveExpressionContext ctx) {
        if (ctx.multiplicativeExpression().size() == 1) {
            return parseMultiplicativeExpression(ctx.multiplicativeExpression(0));
        }
        
        int line = ctx.getStart().getLine();
        int column = ctx.getStart().getCharPositionInLine() + 1;
        ExpressionNode result = parseMultiplicativeExpression(ctx.multiplicativeExpression(0));
        
        for (int i = 1; i < ctx.multiplicativeExpression().size(); i++) {
            String operator = ctx.getChild(2 * (i - 1) + 1).getText();
            result = ExpressionNode.createBinaryOp(line, column, result, operator, parseMultiplicativeExpression(ctx.multiplicativeExpression(i)));
        }
        
        return result;
    }
    
    private ExpressionNode parseMultiplicativeExpression(AlgoGrammarParser.MultiplicativeExpressionContext ctx) {
        if (ctx.unaryExpression().size() == 1) {
            return parseUnaryExpression(ctx.unaryExpression(0));
        }
        
        int line = ctx.getStart().getLine();
        int column = ctx.getStart().getCharPositionInLine() + 1;
        ExpressionNode result = parseUnaryExpression(ctx.unaryExpression(0));
        
        for (int i = 1; i < ctx.unaryExpression().size(); i++) {
            String operator = ctx.getChild(2 * (i - 1) + 1).getText().toLowerCase();
            result = ExpressionNode.createBinaryOp(line, column, result, operator, parseUnaryExpression(ctx.unaryExpression(i)));
        }
        
        return result;
    }
    
    private ExpressionNode parseUnaryExpression(AlgoGrammarParser.UnaryExpressionContext ctx) {
        int line = ctx.getStart().getLine();
        int column = ctx.getStart().getCharPositionInLine() + 1;
        
        if (ctx.SUB() != null || ctx.NON() != null) {
            String operator = ctx.SUB() != null ? "-" : "non";
            ExpressionNode operand = parsePrimaryExpression(ctx.primaryExpression());
            return ExpressionNode.createUnaryOp(line, column, operator, operand);
        }
        
        return parsePrimaryExpression(ctx.primaryExpression());
    }
    
    private ExpressionNode parsePrimaryExpression(AlgoGrammarParser.PrimaryExpressionContext ctx) {
        int line = ctx.getStart().getLine();
        int column = ctx.getStart().getCharPositionInLine() + 1;
        
        if (ctx.IDENTIFIANT() != null && ctx.PARENTHESE_OUVRANTE() != null) {
            // Function call
            String functionName = ctx.IDENTIFIANT().getText();
            CallNode callNode = new CallNode(line, column, functionName);
            
            if (ctx.expression() != null) {
                for (AlgoGrammarParser.ExpressionContext exprCtx : ctx.expression()) {
                    callNode.addArgument(parseExpression(exprCtx));
                }
            }
            
            return ExpressionNode.createFunctionCall(line, column, callNode);
        } else if (ctx.IDENTIFIANT() != null && ctx.LBRACKET() != null) {
            // Array access
            ExpressionNode arrayVar = ExpressionNode.createIdentifier(line, column, ctx.IDENTIFIANT().getText());
            ExpressionNode index = parseExpression(ctx.expression(0));
            return ExpressionNode.createArrayAccess(line, column, arrayVar, index);
        } else if (ctx.IDENTIFIANT() != null) {
            // Vérifier si c'est un appel de fonction non reconnu par ANTLR
            int currentTokenIndex = ctx.getStop().getTokenIndex();
            if (currentTokenIndex + 1 < tokenStream.size()) {
                Token nextToken = tokenStream.get(currentTokenIndex + 1);
                if (nextToken.getType() == AlgoGrammarLexer.PARENTHESE_OUVRANTE) {
                    // C'est un appel de fonction
                    String functionName = ctx.IDENTIFIANT().getText();
                    CallNode callNode = new CallNode(line, column, functionName);
                    
                    // Pour les arguments, on ne peut pas les parser facilement ici
                    // On crée un appel sans arguments pour l'instant
                    return ExpressionNode.createFunctionCall(line, column, callNode);
                }
            }
            // Identifier normal
            return ExpressionNode.createIdentifier(line, column, ctx.IDENTIFIANT().getText());
        } else if (ctx.literal() != null) {
            // Literal (number, string, boolean)
            AlgoGrammarParser.LiteralContext literalCtx = ctx.literal();
            if (literalCtx.NOMBRE() != null) {
                return ExpressionNode.createNumber(line, column, literalCtx.NOMBRE().getText());
            } else if (literalCtx.CHAINE() != null) {
                String str = literalCtx.CHAINE().getText();
                // Remove surrounding quotes
                if (str.startsWith("\"") && str.endsWith("\"")) {
                    str = str.substring(1, str.length() - 1);
                }
                return ExpressionNode.createString(line, column, str);
            } else if (literalCtx.BOOLEEN() != null) {
                return ExpressionNode.createBoolean(line, column, literalCtx.BOOLEEN().getText());
            }
        } else if (ctx.PARENTHESE_OUVRANTE() != null) {
            // Parenthesized expression
            return ExpressionNode.createParenthesized(line, column, parseExpression(ctx.expression(0)));
        } else if (ctx.ensemble() != null) {
            // Set/Array
            ExpressionNode set = ExpressionNode.createSet(line, column);
            AlgoGrammarParser.EnsembleContext ensembleCtx = ctx.ensemble();
            if (ensembleCtx.expression() != null) {
                for (AlgoGrammarParser.ExpressionContext exprCtx : ensembleCtx.expression()) {
                    set.addSetElement(parseExpression(exprCtx));
                }
            }
            return set;
        }
        
        return null;
    }
    
    /**
     * Retourne l'AST construit
     */
    public ProgramNode getRootNode() {
        return rootNode;
    }

    @Override
public void enterPrimaryExpression(AlgoGrammarParser.PrimaryExpressionContext ctx) {
    if (ctx == null) {
        System.err.println("WARNING: ctx is null dans enterPrimaryExpression");
        return;
    }
    try {
        int line = ctx.getStart().getLine();
        int column = ctx.getStart().getCharPositionInLine();
        // Vous pouvez ajouter ici le code de construction AST si nécessaire
    } catch (Exception e) {
        System.err.println("Exception dans enterPrimaryExpression: " + e.getMessage());
    }
}
}

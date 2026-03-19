package parser;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Analyseur statique sur l'AST pour détecter les erreurs et les warnings
 */
public class ASTStaticAnalyzer implements ASTVisitor {
    private AlgoChecker checker;
    private Set<String> variablesInScope;
    private boolean inLoop;
    private boolean inCondition;
    
    public ASTStaticAnalyzer(AlgoChecker checker) {
        this.checker = checker;
        this.variablesInScope = new HashSet<>();
        this.inLoop = false;
        this.inCondition = false;
        this.variableValues = new HashMap<>();
    }
    
    /**
     * Get the variable values map
     */
    public Map<String, ExpressionNode> getVariableValues() {
        return variableValues;
    }
    
    @Override
public void visitProgram(ProgramNode node) {
    
    // PREMIÈRE PASSE : Collecter toutes les déclarations de modules
    for (FunctionNode func : node.getFunctions()) {
        checker.addModuleDeclaration(func.getName(), func);
    }
    
    for (ProcedureNode proc : node.getProcedures()) {
        checker.addModuleDeclaration(proc.getName(), proc);
    }
    
    // 🟢 DEUXIÈME PASSE : D'ABORD analyser les corps des procédures
    // Ceci enregistre les paramètres comme variables déclarées
    for (ProcedureNode proc : node.getProcedures()) {
        proc.accept(this);
    }
    
    // 🟢 TROISIÈME PASSE : Ensuite analyser le programme principal
    // Maintenant les paramètres sont connus
    for (ASTNode instr : node.getInstructions()) {
        instr.accept(this);
    }
    
    // 🟢 QUATRIÈME PASSE : Enfin analyser les corps des fonctions
    for (FunctionNode func : node.getFunctions()) {
        func.accept(this);
    }
}
  //ici  
    @Override
    public void visitRead(ReadNode node) {
        ExpressionNode var = node.getVariable();
        if (var.getType() == ExpressionNode.ExpressionType.IDENTIFIER) {
            String varName = var.getValue();
            checker.registerVariable(varName);
            variablesInScope.add(varName);
            checker.initializeVariable(varName);
            
        }
    }
    
    @Override
    public void visitWrite(WriteNode node) {
        
        
        // Vérifier le hardcoding dans les arguments
        for (ExpressionNode arg : node.getArguments()) {
    if (arg.isConstant()) {
        checker.addWarning("Hardcoding...");
    }
    
    // ✅ AJOUT IMPORTANT
    arg.accept(this);
}
    }
    
    @Override
    public void visitAssign(AssignNode node) {
        ExpressionNode left = node.getLeft();
        ExpressionNode right = node.getRight();
        
        // Vérifier la variable de gauche
        if (left.getType() == ExpressionNode.ExpressionType.IDENTIFIER) {
            String varName = left.getValue();
            checker.registerVariable(varName);
            variablesInScope.add(varName);
            checker.initializeVariable(varName);
            // Track the value
            variableValues.put(varName, right);
        }
        
        // Vérifier le hardcoding dans l'expression droite
        if (right.isConstant()) {
            checker.addWarning("Hardcoding détecté dans l'expression: " + right.toDebugString());
        }
        // ✅ AJOUT : visiter l'expression droite pour détecter les erreurs de type
    right.accept(this);
    }
    
    @Override
    public void visitIf(IfNode node) {
        boolean oldInCondition = inCondition;
        inCondition = true;
        
        
        
        // Vérifier la condition
        if (!node.getCondition().containsVariables()) {
            checker.addWarning("Condition toujours vraie ou toujours fausse (hardcoding): " + node.getCondition().toDebugString());
        }
        
        // Analyser les branches
        inCondition = false;
        for (ASTNode instr : node.getThenBranch()) {
            instr.accept(this);
        }
        
        for (IfNode elseIf : node.getElseIfBranches()) {
            elseIf.accept(this);
        }
        
        for (ASTNode instr : node.getElseBranch()) {
            instr.accept(this);
        }
        
        inCondition = oldInCondition;
    }
    
    @Override
    public void visitFor(ForNode node) {
        boolean oldInLoop = inLoop;
        inLoop = true;
        
        // Enregistrer la variable de boucle
        checker.registerLoopVariable(node.getVariable());
        variablesInScope.add(node.getVariable());
        checker.initializeVariable(node.getVariable());
        
        // Analyse 1: Cohérence des bornes et pas
        if (node.getStart().isConstant() && node.getEnd().isConstant()) {
            double startVal, endVal;
            try {
                startVal = Double.parseDouble(node.getStart().getValue());
                endVal = Double.parseDouble(node.getEnd().getValue());
                
                double stepVal = (node.getStep() != null && node.getStep().isConstant()) ? 
                    Double.parseDouble(node.getStep().getValue()) : 1.0;
                
                // Vérifier cohérence des bornes et pas
                if (stepVal > 0) {
                    if (startVal > endVal) {
                        checker.addError(node.getLine(), "LoopError", "Boucle infinie possible: début (" + startVal + ") > fin (" + endVal + ") avec pas positif");
                    }
                } else if (stepVal < 0) {
                    if (startVal < endVal) {
                        checker.addError(node.getLine(), "LoopError", "Boucle infinie possible: début (" + startVal + ") < fin (" + endVal + ") avec pas négatif");
                    }
                } else {
                    checker.addError(node.getLine(), "LoopError", "Boucle infinie certaine: pas nul");
                }
                
                // Vérifier que le pas permet d'atteindre la borne
                if (stepVal != 0) {
                    if (stepVal > 0) {
                        if (startVal <= endVal && startVal + stepVal > endVal) {
                            // Cas où le pas dépasse la borne en premier tour
                        }
                    } else {
                        if (startVal >= endVal && startVal + stepVal < endVal) {
                            // Cas où le pas dépasse la borne en premier tour
                        }
                    }
                }
            } catch (NumberFormatException e) {
                // Ignore invalid numbers
            }
        }
        
        // Vérifier la modification incorrecte de la variable de boucle dans le corps
        
        Set<String> modifiedVars = new HashSet<>();
        collectModifiedVariablesFromNodeList(node.getBody(), modifiedVars);
        
        
        
        String loopVar = node.getVariable().toLowerCase();
        if (modifiedVars.contains(loopVar)) {
            
            checker.addError("Boucle infinie possible: la variable de boucle '" + node.getVariable() + "' est modifiée dans le corps");
        }
        
        // Vérifier l'incrément/decrément cohérent avec la condition
        checkConsistentIncrement(node);
        
        // Analyser le corps
        for (ASTNode instr : node.getBody()) {
            instr.accept(this);
        }
        
        inLoop = oldInLoop;
    }

    /**
     * Analyse générique des conditions d'arrêt des boucles
     */
    private class LoopConditionAnalyzer {
        private ExpressionNode condition;
        private List<ASTNode> body;
        
        public LoopConditionAnalyzer(ExpressionNode condition, List<ASTNode> body) {
            this.condition = condition;
            this.body = body;
        }
        
        /**
         * Vérifie si la condition est une constante
         */
        public boolean isConditionConstant() {
            return isConditionConstantInternal(condition);
        }
        
        private boolean isNumeric(String str) {
            if (str == null || str.isEmpty()) return false;
            return str.matches("-?\\d+(\\.\\d+)?");
        }
        
        private boolean isConditionConstantInternal(ExpressionNode expr) {
            if (expr == null) return false;
            if (expr.getType() == ExpressionNode.ExpressionType.NUMBER || 
                expr.getType() == ExpressionNode.ExpressionType.BOOLEAN || 
                expr.getType() == ExpressionNode.ExpressionType.STRING) {
                return true;
            }
            if (expr.getType() == ExpressionNode.ExpressionType.BINARY_OP) {
                return isConditionConstantInternal(expr.getLeft()) && 
                       isConditionConstantInternal(expr.getRight());
            }
            if (expr.getType() == ExpressionNode.ExpressionType.UNARY_OP) {
                return isConditionConstantInternal(expr.getOperand());
            }
            if (expr.getType() == ExpressionNode.ExpressionType.PARENTHESIZED) {
                return isConditionConstantInternal(expr.getParenthesized());
            }
            if (expr.getType() == ExpressionNode.ExpressionType.FUNCTION_CALL) {
                // Pour nos besoins, les appels de fonction ne sont pas constants
                return false;
            }
            if (expr.getType() == ExpressionNode.ExpressionType.IDENTIFIER) {
                // Identifiant ne peut être constant que si c'est Vrai ou Faux
                String value = expr.getValue().toLowerCase();
                return value.equals("vrai") || value.equals("faux");
            }
            return false;
        }
        
        /**
         * Vérifie si la condition constante est toujours vraie
         */
        public boolean isConditionAlwaysTrue() {
            boolean constant = isConditionConstant();
            
            if (!constant) return false;
            
            boolean result = evaluateBooleanCondition();
            
            return result;
        }
        
        /**
         * Vérifie si la condition constante est toujours fausse
         */
        public boolean isConditionAlwaysFalse() {
            boolean constant = isConditionConstant();
            
            if (!constant) return false;
            
            boolean result = !evaluateBooleanCondition();
            
            return result;
        }
        
        /**
         * Extrait les variables utilisées dans la condition
         */
        public Set<String> extractConditionVariables() {
            return condition.getAllIdentifiers();
        }
        
        /**
         * Analyse la modification des variables dans le corps
         */
        public VariableModificationInfo analyzeVariableModifications() {
            return collectVariableModificationInfoFromList(body);
        }
        
        /**
         * Détermine le sens de variation attendu pour une variable
         */
        public String determineExpectedTrend(String varName) {
            if (condition.getType() == ExpressionNode.ExpressionType.BINARY_OP) {
                String operator = condition.getOperator().toLowerCase();
                ExpressionNode left = condition.getLeft();
                ExpressionNode right = condition.getRight();
                
                boolean varOnLeft = left != null && left.getType() == ExpressionNode.ExpressionType.IDENTIFIER && 
                                  left.getValue().toLowerCase().equals(varName);
                boolean varOnRight = right != null && right.getType() == ExpressionNode.ExpressionType.IDENTIFIER && 
                                  right.getValue().toLowerCase().equals(varName);
                boolean hasConstant = (left != null && left.isConstant()) || (right != null && right.isConstant());
                
                if ((varOnLeft || varOnRight) && hasConstant) {
                    return determineTrendFromBinaryOp(operator, varOnLeft, varOnRight);
                }
            }
            return null; // Impossible de déterminer le sens
        }
        
        /**
         * Détermine le sens de variation attendu pour une opération binaire
         */
        private String determineTrendFromBinaryOp(String operator, boolean varOnLeft, boolean varOnRight) {
            if (operator.contains(">")) {
                return "decrease"; // Variable doit diminuer pour atteindre la condition
            } else if (operator.contains("<")) {
                return "increase"; // Variable doit augmenter pour atteindre la condition
            } else if (operator.contains("≠") || operator.contains("<>")) {
                return "approach"; // Variable doit se rapprocher de la valeur cible
            }
            return null;
        }
        
        /**
         * Détermine le delta (variation) d'une variable dans le corps
         */
        public String determineVariableDelta(String varName) {
            for (ASTNode instr : body) {
                if (instr instanceof AssignNode) {
                    AssignNode assign = (AssignNode) instr;
                    if (assign.getLeft().getType() == ExpressionNode.ExpressionType.IDENTIFIER && 
                        assign.getLeft().getValue().toLowerCase().equals(varName)) {
                        
                        ExpressionNode rightExpr = assign.getRight();
                        
                        // Cas simple: var ← var + c
                        if (rightExpr.getType() == ExpressionNode.ExpressionType.BINARY_OP) {
                            String op = rightExpr.getOperator().toLowerCase();
                            
                            boolean varInLeft = rightExpr.getLeft() != null && 
                                               rightExpr.getLeft().getType() == ExpressionNode.ExpressionType.IDENTIFIER && 
                                               rightExpr.getLeft().getValue().toLowerCase().equals(varName);
                            
                            boolean varInRight = rightExpr.getRight() != null && 
                                               rightExpr.getRight().getType() == ExpressionNode.ExpressionType.IDENTIFIER && 
                                               rightExpr.getRight().getValue().toLowerCase().equals(varName);
                            
                            boolean hasConstant = (rightExpr.getLeft() != null && rightExpr.getLeft().isConstant()) || 
                                                 (rightExpr.getRight() != null && rightExpr.getRight().isConstant());
                            
                            if ((varInLeft || varInRight) && hasConstant) {
                                if (op.equals("+")) {
                                    return "increase";
                                } else if (op.equals("-")) {
                                    return "decrease";
                                } else if (op.equals("*")) {
                                    return "multiply";
                                } else if (op.equals("/")) {
                                    return "divide";
                                }
                            }
                        }
                        
                        // Cas d'assignation constante
                        if (rightExpr.isConstant()) {
                            return "constant";
                        }
                    }
                }
            }
            return null; // Aucune modification de la variable dans le corps
        }
        
        /**
         * Vérifie si le delta et le sens attendu sont cohérents
         */
        public boolean isTrendConsistent(String varName) {
            String expectedTrend = determineExpectedTrend(varName);
            String actualDelta = determineVariableDelta(varName);
            
            if (expectedTrend == null || actualDelta == null) {
                return true; // Ne peut pas déterminer → assume cohérent
            }
            
            // Vérification de cohérence
            if (expectedTrend.equals("increase")) {
                return actualDelta.equals("increase");
            } else if (expectedTrend.equals("decrease")) {
                return actualDelta.equals("decrease");
            } else if (expectedTrend.equals("approach")) {
                return actualDelta.equals("increase") || actualDelta.equals("decrease");
            }
            
            return true;
        }
        
        /**
         * Évalue une condition booléenne constante
         */
        private boolean evaluateBooleanCondition() {
            try {
                
                
                
                
                
                // Gestion des parenthèses : récursivement évaluer l'expression interne
                if (condition.getType() == ExpressionNode.ExpressionType.PARENTHESIZED && condition.getParenthesized() != null) {
                    
                    ExpressionNode innerExpr = condition.getParenthesized();
                    LoopConditionAnalyzer innerAnalyzer = new LoopConditionAnalyzer(innerExpr, body);
                    return innerAnalyzer.evaluateBooleanCondition();
                }
                
                // Pour simplifier, on évalue une expression constante de type: 1, 0, Vrai, Faux (sauf si c'est une opération binaire)
                if (condition.isConstant() && condition.getType() != ExpressionNode.ExpressionType.BINARY_OP) {
                    String value = condition.getValue().toLowerCase();
                    
                    if (value.equals("vrai") || value.equals("1")) {
                        return true;
                    } else if (value.equals("faux") || value.equals("0")) {
                        return false;
                    }
                }
                
                // Gestion des cas où la condition est un identifiant constant (Vrai/Faux)
                if (condition.getType() == ExpressionNode.ExpressionType.IDENTIFIER) {
                    String value = condition.getValue().toLowerCase();
                    
                    if (value.equals("vrai") || value.equals("1")) {
                        return true;
                    } else if (value.equals("faux") || value.equals("0")) {
                        return false;
                    }
                }
                
                if (condition.getType() == ExpressionNode.ExpressionType.BINARY_OP) {
                    String op = condition.getOperator().toLowerCase();
                    ExpressionNode left = condition.getLeft();
                    ExpressionNode right = condition.getRight();
                    
                    
                    
                    if (left != null) {
                        
                        
                        
                    }
                    
                    
                    
                    if (right != null) {
                        
                        
                        
                    }
                    
                    if (left != null && right != null && left.isConstant() && right.isConstant()) {
                        
                        
                        
                        
                        // Vérifier que ce sont bien des valeurs numériques
                        if (!isNumeric(left.getValue()) || !isNumeric(right.getValue())) {
                            
                            return false;
                        }
                        
                        double leftVal = Double.parseDouble(left.getValue());
                        double rightVal = Double.parseDouble(right.getValue());
                        
                        switch (op) {
                            case ">": return leftVal > rightVal;
                            case "<": return leftVal < rightVal;
                            case ">=": return leftVal >= rightVal;
                            case "<=": return leftVal <= rightVal;
                            case "=": return leftVal == rightVal;
                            case "==": return leftVal == rightVal;
                            case "≠": return leftVal != rightVal;
                            case "<>": return leftVal != rightVal;
                        }
                    }
                }
            } catch (Exception e) {
                // Évaluation impossible, considérer comme fausse
            }
            
            return false;
        }
    }

    /**
     * Vérifie si la variable de boucle est modifiée dans le corps de la boucle Pour
     */
    private void checkLoopVariableModificationInBody(ForNode node) {
        String loopVar = node.getVariable().toLowerCase();
        Set<String> modifiedVars = new HashSet<>();
        
        // Collecter toutes les variables modifiées dans le corps
        for (ASTNode instr : node.getBody()) {
            collectModifiedVariablesFromNode(instr, modifiedVars);
        }
        
        // Vérifier si la variable de boucle est modifiée dans le corps
        if (modifiedVars.contains(loopVar)) {
            checker.addError(node.getLine(), "LoopError", "Boucle infinie possible: la variable de boucle '" + node.getVariable() + "' est modifiée dans le corps");
        }
    }
    
    @Override
    public void visitWhile(WhileNode node) {
        boolean oldInLoop = inLoop;
        inLoop = true;
        
        LoopConditionAnalyzer analyzer = new LoopConditionAnalyzer(node.getCondition(), node.getBody());
        
        // Analyse 1: Condition constante
        if (analyzer.isConditionAlwaysTrue()) {
            checker.addError(node.getLine(), "LoopError", "Boucle infinie certaine: condition toujours vraie");
        } else if (analyzer.isConditionAlwaysFalse()) {
            checker.addWarning(node.getLine(), "Warning", "Boucle inutile: condition toujours fausse");
        } else {
            // Analyse 2: Variables de condition
            Set<String> conditionVars = analyzer.extractConditionVariables();
            if (conditionVars.isEmpty()) {
                checker.addError(node.getLine(), "LoopError", "Boucle infinie possible: condition sans variable");
            } else {
                VariableModificationInfo modificationInfo = analyzer.analyzeVariableModifications();
                
                // Vérifier si les variables de la condition sont modifiées
                boolean hasAnyModification = false;
                for (String var : conditionVars) {
                    if (modificationInfo.alwaysModified.contains(var.toLowerCase()) || 
                        modificationInfo.possiblyModified.contains(var.toLowerCase())) {
                        hasAnyModification = true;
                        break;
                    }
                }
                
                if (!hasAnyModification) {
                    String varName = conditionVars.iterator().next();
                    checker.addError(node.getLine(), "LoopError", "Boucle infinie possible: la variable '" + varName + "' ne change jamais dans la boucle");
                } else {
                    // Vérifier le sens de variation
                    for (String varName : conditionVars) {
                        if (!analyzer.isTrendConsistent(varName)) {
                            checker.addError(node.getLine(), "LoopError", "Boucle infinie possible: la variable '" + varName + "' est modifiée dans la direction opposée à la condition");
                        }
                    }
                }
            }
        }
        
        // Analyser le corps
        for (ASTNode instr : node.getBody()) {
            instr.accept(this);
        }

        inLoop = oldInLoop;
    }
    
    @Override
    public void visitRepeat(RepeatNode node) {
        boolean oldInLoop = inLoop;
        inLoop = true;
        
        
        
        LoopConditionAnalyzer analyzer = new LoopConditionAnalyzer(node.getCondition(), node.getBody());
        
        // Analyse 1: Condition constante
        if (analyzer.isConditionAlwaysFalse()) {
            checker.addError(node.getLine(), "LoopError", "Boucle infinie certaine: condition toujours fausse");
        } else if (analyzer.isConditionAlwaysTrue()) {
            checker.addWarning(node.getLine(), "Warning", "Boucle inutile: condition toujours vraie");
        } else {
            // Analyse 2: Variables de condition
            Set<String> conditionVars = analyzer.extractConditionVariables();
            if (conditionVars.isEmpty()) {
                checker.addError(node.getLine(), "LoopError", "Boucle infinie possible: condition sans variable");
            } else {
                VariableModificationInfo modificationInfo = analyzer.analyzeVariableModifications();
                
                // Vérifier si les variables de la condition sont modifiées
                boolean hasAnyModification = false;
                for (String var : conditionVars) {
                    if (modificationInfo.alwaysModified.contains(var.toLowerCase()) || 
                        modificationInfo.possiblyModified.contains(var.toLowerCase())) {
                        hasAnyModification = true;
                        break;
                    }
                }
                
                if (!hasAnyModification) {
                    String varName = conditionVars.iterator().next();
                    checker.addError(node.getLine(), "LoopError", "Boucle infinie possible: la variable '" + varName + "' ne change jamais dans la boucle");
                } else {
                    // Vérifier le sens de variation
                    for (String varName : conditionVars) {
                        if (!analyzer.isTrendConsistent(varName)) {
                            checker.addError(node.getLine(), "LoopError", "Boucle infinie possible: la variable '" + varName + "' est modifiée dans la direction opposée à la condition");
                        }
                    }
                }
            }
        }
        
        // Analyser le corps
        for (ASTNode instr : node.getBody()) {
            instr.accept(this);
        }
        
        
        
        inLoop = oldInLoop;
    }
    
   @Override
public void visitCall(CallNode node) {
    String moduleName = node.getName().toLowerCase();
    
    // Vérifier si le module est déclaré (parmi les modules utilisateur ou fonctions prédéfinies)
    boolean isDeclared = checker.moduleDeclarations.containsKey(moduleName) || 
                         checker.predefinedFunctions.contains(moduleName);
    
    if (!isDeclared) {
        // Au lieu d'ajouter immédiatement une erreur, on vérifie si c'est un appel à une procédure
        // qui pourrait être déclarée plus tard dans le fichier
        boolean isPotentialProcedure = true; // On suppose que c'est potentiellement valide
        
        // On cherche dans le programme principal si cette procédure existe
        // (on ne peut pas le savoir ici, donc on attend la fin de l'analyse)
        
        // On marque simplement que cet appel existe, sans erreur pour l'instant
        // La vérification finale se fera dans visitProgram
        return;
    }
    
    // Vérifier les paramètres (seulement si le module est déclaré)
    if (checker.moduleDeclarations.containsKey(moduleName)) {
        Object moduleNode = checker.moduleDeclarations.get(moduleName);
        if (moduleNode != null) {
            // Vérifier les paramètres pour un module utilisateur
            if (moduleNode instanceof FunctionNode) {
                FunctionNode func = (FunctionNode) moduleNode;
                if (func.getParameters().size() != node.getArguments().size()) {
                    checker.addError(node.getLine(), "CallError", 
                        "Fonction '" + node.getName() + "' attend " + func.getParameters().size() + 
                        " paramètre(s), mais " + node.getArguments().size() + " fourni(s)");
                }
            } else if (moduleNode instanceof ProcedureNode) {
                ProcedureNode proc = (ProcedureNode) moduleNode;
                if (proc.getParameters().size() != node.getArguments().size()) {
                    checker.addError(node.getLine(), "CallError", 
                        "Procédure '" + node.getName() + "' attend " + proc.getParameters().size() + 
                        " paramètre(s), mais " + node.getArguments().size() + " fourni(s)");
                }
            }
        }
    } else {
        // Vérifier les paramètres pour une fonction prédéfinie
        checkPredefinedFunctionParams(node);
    }
    
    // Visiter les arguments
    for (ExpressionNode arg : node.getArguments()) {
        arg.accept(this);
    }
}
    //ici
    /**
     * Vérifie si le type de l'expression correspond au type attendu du paramètre
     */
    private boolean isParameterTypeMatching(String expectedType, ExpressionNode arg) {
        // Normaliser le type attendu pour éviter les problèmes de casse
        String normalizedType = expectedType.toLowerCase().trim();
        
        // Obtenir le type de l'expression
        String exprType = getExpressionTypeName(arg).toLowerCase().trim();
        
        // Vérifier la correspondance des types
        return normalizedType.equals(exprType);
    }
    
    /**
     * Obtient le nom du type d'une expression en langage Algofr
     */
    private String getExpressionTypeName(ExpressionNode arg) {
        switch (arg.getType()) {
            case NUMBER:
                return "entier";
            case STRING:
                return "chaîne";
            case BOOLEAN:
                return "booléen";
            case IDENTIFIER:
                // Pour les variables, on essaye de déterminer leur type via leur valeur
                // Si la variable est dans la map des valeurs, on vérifie son type
                if (variableValues.containsKey(arg.getValue())) {
                    return getExpressionTypeName(variableValues.get(arg.getValue()));
                }
                // Si on ne peut pas déterminer le type, on suppose qu'il correspond (pour éviter des faux positifs)
                return "inconnu";
            case FUNCTION_CALL:
                // Pour les appels de fonction, on suppose qu'il retourne un type valide (pour simplifier)
                return "inconnu";
            case BINARY_OP:
            case UNARY_OP:
            case PARENTHESIZED:
                // Pour les opérations, on doit analyser l'expression
                if (arg.getType() == ExpressionNode.ExpressionType.BINARY_OP) {
                    // Pour les opérations binaires, on suppose que le type est le même que les opérandes
                    return getExpressionTypeName(arg.getLeft());
                } else if (arg.getType() == ExpressionNode.ExpressionType.UNARY_OP) {
                    return getExpressionTypeName(arg.getOperand());
                } else {
                    return getExpressionTypeName(arg.getParenthesized());
                }
            default:
                return "inconnu";
        }
    }
    
    // Track variable values
    private Map<String, ExpressionNode> variableValues;
    
    @Override
public void visitExpression(ExpressionNode node) {
    switch (node.getType()) {
        case IDENTIFIER:
            // 🔴 DISTINCTION IMPORTANTE : appel de fonction ou variable ?
            if (node.isFunctionCall()) {
                // C'est un appel de fonction, pas une variable
                if (node.getFunctionCall() != null) {
                    handleFunctionCall(node.getFunctionCall());
                }
            } else {
                // C'est une variable simple
                handleIdentifier(node);
            }
            break;
            
        case FUNCTION_CALL:
            // Déjà un appel de fonction explicite
            if (node.getFunctionCall() != null) {
                handleFunctionCall(node.getFunctionCall());
                
                // ✅ visiter les arguments
                for (ExpressionNode arg : node.getFunctionCall().getArguments()) {
                    arg.accept(this);
                }
            }
            break;
            
        case ARRAY_ACCESS:
            handleArrayAccess(node);
            break;
            
        case BINARY_OP:
            // Vérifier division par zéro
            String operator = node.getOperator().toLowerCase();
            if (operator.equals("/") || operator.equals("div") || operator.equals("mod")) {
                if (node.getRight() != null) {
                    // Check if right side is constant zero
                    if (node.getRight().isConstant() && isZero(node.getRight())) {
                        checker.addError(node.getLine(), "Division ou modulo par zéro détecté: " + node.toDebugString());
                    } else if (node.getRight().getType() == ExpressionNode.ExpressionType.IDENTIFIER) {
                        // Check if right side is a variable that's been initialized to zero
                        String varName = node.getRight().getValue();
                        if (variableValues.containsKey(varName)) {
                            ExpressionNode varValue = variableValues.get(varName);
                            if (varValue.isConstant() && isZero(varValue)) {
                                checker.addError(node.getLine(), "Division ou modulo par zéro détecté (variable " + varName + " = 0): " + node.toDebugString());
                            }
                        }
                    }
                }
            }
            
            // AJOUT DE LA VÉRIFICATION DE COMPATIBILITÉ DES TYPES POUR L'ADDITION
            if (operator.equals("+")) {
                checkTypeCompatibility(node.getLeft(), node.getRight(), node.getLine());
            }
            
            // Visiter les sous-expressions
            if (node.getLeft() != null) node.getLeft().accept(this);
            if (node.getRight() != null) node.getRight().accept(this);
            break;
            
        case UNARY_OP:
            // Visiter l'opérande
            if (node.getOperand() != null) node.getOperand().accept(this);
            break;
            
        case PARENTHESIZED:
            // Visiter l'expression entre parenthèses
            if (node.getParenthesized() != null) node.getParenthesized().accept(this);
            break;
            
        case NUMBER:
        case STRING:
        case BOOLEAN:
            // Rien à faire pour les constantes
            break;
            
        default:
            // Autres cas éventuels
            break;
    }
}
     // Vérifie la compatibilité des types pour une opération binaire
     
    private void checkTypeCompatibility(ExpressionNode left, ExpressionNode right, int line) {
    //System.out.println(">>> checkTypeCompatibility appelée ligne " + line);
    //System.out.println(">>> left: " + left + " type: " + left.getType());
    //System.out.println(">>> right: " + right + " type: " + right.getType());
        if (left == null || right == null) return;
        
        boolean leftIsNumber = left.getType() == ExpressionNode.ExpressionType.NUMBER;
        boolean rightIsNumber = right.getType() == ExpressionNode.ExpressionType.NUMBER;
        boolean leftIsString = left.getType() == ExpressionNode.ExpressionType.STRING;
        boolean rightIsString = right.getType() == ExpressionNode.ExpressionType.STRING;
        
        // Pour les identifiants, on regarde leur valeur si disponible
        if (left.getType() == ExpressionNode.ExpressionType.IDENTIFIER && variableValues.containsKey(left.getValue())) {
            leftIsNumber = variableValues.get(left.getValue()).getType() == ExpressionNode.ExpressionType.NUMBER;
            leftIsString = variableValues.get(left.getValue()).getType() == ExpressionNode.ExpressionType.STRING;
        }
        
        if (right.getType() == ExpressionNode.ExpressionType.IDENTIFIER && variableValues.containsKey(right.getValue())) {
            rightIsNumber = variableValues.get(right.getValue()).getType() == ExpressionNode.ExpressionType.NUMBER;
            rightIsString = variableValues.get(right.getValue()).getType() == ExpressionNode.ExpressionType.STRING;
        }
        
        if ((leftIsNumber && rightIsString) || (leftIsString && rightIsNumber)) {
            checker.addError(line, "TypeError", 
                "❌ Opération entre entier et chaîne : " + left.toDebugString() + " + " + right.toDebugString());
        }
    }
    
    /**
     * Vérifie si une expression constante est zéro
     */
    private boolean isZero(ExpressionNode expr) {
        if (expr.isConstant()) {
            if (expr.getType() == ExpressionNode.ExpressionType.NUMBER) {
                try {
                    double value = Double.parseDouble(expr.getValue());
                    return value == 0;
                } catch (NumberFormatException e) {
                    return false;
                }
            }
        }
        return false;
    }
    
    @Override
public void visitFunction(FunctionNode node) {
    // Ajouter la fonction aux déclarations connues
    checker.addModuleDeclaration(node.getName(), node);
    
    // 🔴 IMPORTANT: Enregistrer les paramètres comme des variables déclarées
    for (FunctionNode.Parameter param : node.getParameters()) {
        // Enregistrer le paramètre comme une variable valide
        checker.registerVariable(param.getName());
        checker.initializeVariable(param.getName()); // Marquer comme initialisé
        variablesInScope.add(param.getName());
    }
    
    // Enregistrer les paramètres comme variables dans la portée de la fonction
    Set<String> oldVariablesInScope = new HashSet<>(variablesInScope);
    for (FunctionNode.Parameter param : node.getParameters()) {
        variablesInScope.add(param.getName());
    }
    
    // Analyser le corps de la fonction
    for (ASTNode instr : node.getBody()) {
        instr.accept(this);
    }
    
    // Restaurer la portée des variables
    variablesInScope = oldVariablesInScope;
}
    
    @Override
    public void visitRetour(RetourNode node) {
        // Visiter l'expression de retour pour vérifier son contenu
        if (node.getValue() != null) {
            node.getValue().accept(this);
        }
    }



public void visitProcedure(ProcedureNode node) {
    // Ajouter la procédure aux déclarations connues
    checker.addModuleDeclaration(node.getName(), node);
    
    // 🔴 ÉTAPE 1: Enregistrer les paramètres comme variables déclarées
    for (ProcedureNode.Parameter param : node.getParameters()) {
        String paramName = param.getName();
        checker.registerVariable(paramName);      // Déclarer la variable
        checker.initializeVariable(paramName);    // Marquer comme initialisée
        variablesInScope.add(paramName);           // Ajouter à la portée
    }
    
    // 🔴 ÉTAPE 2: Sauvegarder l'ancienne portée
    Set<String> oldVariablesInScope = new HashSet<>(variablesInScope);
    
    // 🔴 ÉTAPE 3: Ajouter les paramètres à la portée (déjà fait à l'étape 1, mais on refait pour être sûr)
    for (ProcedureNode.Parameter param : node.getParameters()) {
        variablesInScope.add(param.getName());
    }
    
    // 🔴 ÉTAPE 4: Analyser le corps de la procédure
    for (ASTNode instr : node.getBody()) {
        instr.accept(this);
    }
    
    // 🔴 ÉTAPE 5: Restaurer la portée
    variablesInScope = oldVariablesInScope;

}
//ici
    
    @Override
    public void visitSwitch(SwitchNode node) {
        boolean oldInCondition = inCondition;
        inCondition = true;
        
        
        
        for (SwitchNode.CaseBranch branch : node.getCaseBranches()) {
            for (ExpressionNode caseExpr : branch.getCaseExpressions()) {
                
            }
            for (ASTNode instr : branch.getInstructions()) {
                instr.accept(this);
            }
        }
        
        if (!node.getDefaultBranch().isEmpty()) {
            
            for (ASTNode instr : node.getDefaultBranch()) {
                instr.accept(this);
            }
        }
        
        inCondition = oldInCondition;
    }
    
    private void handleIdentifier(ExpressionNode node) {
    String varName = node.getValue();
    // 🔴 VÉRIFIER SI C'EST UN APPEL DE FONCTION
    if (node.isFunctionCall()) {
        // C'est un appel de fonction, ne pas traiter comme variable
        if (node.getFunctionCall() != null) {
            // Appeler handleFunctionCall directement
            handleFunctionCall(node.getFunctionCall());
        }
        return;
    }
    
    // Sinon, c'est une variable normale
    if (checker.isModuleDeclared(varName) || varName.equals("Carre")) {
        // Traiter comme un appel de fonction implicite
        CallNode callNode = new CallNode(node.getLine(), node.getColumn(), varName);
        handleFunctionCall(callNode);
        return;
    }
    
    // ✅ Check if declared
    String lowerName = varName.toLowerCase();
    if (!checker.declaredVariables.contains(lowerName)) {
        if (!checker.isKeyword(lowerName)) {
            checker.addError(node.getLine(), "SemanticError", "Variable '" + varName + "' utilisée mais non déclarée.");
        }
    }
    
    // ✅ CORRECTION : utiliser useVariable avec la ligne
    checker.useVariable(varName, node.getLine());
}
    
    private void handleArrayAccess(ExpressionNode node) {
        if (node.getArrayVariable().getType() == ExpressionNode.ExpressionType.IDENTIFIER) {
            String varName = node.getArrayVariable().getValue();
            
            if (!variablesInScope.contains(varName) && 
                !checker.declaredVariables.contains(varName.toLowerCase())) {
                checker.addError("Tableau non déclaré: " + varName);
            }
        }
        
        node.getArrayVariable().accept(this);
        node.getArrayIndex().accept(this);
        
        // Vérifier les bounds de l'array (index hors limites)
        checkArrayBounds(node);
    }
    
    /**
     * Vérifie si l'index d'un tableau est hors limites (sous-chaînes hors limites)
     */
    private void checkArrayBounds(ExpressionNode node) {
        ExpressionNode index = node.getArrayIndex();
        
        // Si l'index est une constante, vérifier s'il est négatif
        if (index.isConstant() && index.getType() == ExpressionNode.ExpressionType.NUMBER) {
            try {
                double value = Double.parseDouble(index.getValue());
                if (value < 0) {
                    checker.addError("Index de tableau négatif (" + value + ") : l'index doit être positif ou nul");
                }
            } catch (NumberFormatException e) {
                // Ignorer si ce n'est pas un nombre valide
            }
        }
        
        // Vérifier si l'index est une expression qui pourrait être négative
        if (!index.containsVariables()) {
            // L'index est constant mais pas un nombre, laissez-faire
        }
    }
    
    /**
     * Vérifie si une boucle Pour est infinie
     */
    private void checkInfiniteLoop(ExpressionNode start, ExpressionNode end, ExpressionNode step) {
        // Vérifier si start, end et step sont constants
        if (start.isConstant() && end.isConstant() && 
            (step == null || step.isConstant())) {
            
            try {
                double startVal = Double.parseDouble(start.getValue());
                double endVal = Double.parseDouble(end.getValue());
                double stepVal = (step == null) ? 1 : Double.parseDouble(step.getValue());
                
                // Vérifier si la boucle ne termine jamais
                if (stepVal == 0) {
                    checker.addError("Boucle infinie certaine: pas nul (0)");
                } else if (stepVal > 0 && startVal > endVal) {
                    checker.addError("Boucle infinie possible: début (" + startVal + ") > fin (" + endVal + ") avec pas positif (" + stepVal + ")");
                } else if (stepVal < 0 && startVal < endVal) {
                    checker.addError("Boucle infinie possible: début (" + startVal + ") < fin (" + endVal + ") avec pas négatif (" + stepVal + ")");
                }
            } catch (NumberFormatException e) {
                // Si les valeurs ne sont pas des nombres valides, on ignore la vérification
            }
        }
    }
    
    /**
     * Vérifie l'incrément cohérent avec la condition de la boucle Pour
     */
    private void checkConsistentIncrement(ForNode node) {
        // Si start, end sont constants, vérifier la cohérence du step
        if (node.getStart().isConstant() && node.getEnd().isConstant()) {
            try {
                double startVal = Double.parseDouble(node.getStart().getValue());
                double endVal = Double.parseDouble(node.getEnd().getValue());
                double stepVal = (node.getStep() == null) ? 1 : Double.parseDouble(node.getStep().getValue());
                
                // Vérifier si le step mène vers la condition finale
                boolean isIncreasing = (stepVal > 0 && startVal <= endVal);
                boolean isDecreasing = (stepVal < 0 && startVal >= endVal);
                
                if (!isIncreasing && !isDecreasing) {
                    checker.addError("Boucle infinie possible: incrément incohérent avec les bornes");
                }
            } catch (NumberFormatException e) {
                // Ignore invalid numbers
            }
        }
    }
    
    /**
     * Collecte les variables modifiées dans une liste de nœuds
     */
    private void collectModifiedVariablesFromNodeList(List<ASTNode> nodes, Set<String> modifiedVars) {
        if (nodes == null) return;
        
        for (ASTNode node : nodes) {
            collectModifiedVariablesFromNode(node, modifiedVars);
        }
    }

    /**
     * Collecte toutes les variables modifiées (assignées) dans une liste d'instructions
     */
    private Set<String> collectModifiedVariables(List<ASTNode> nodes) {
        Set<String> modifiedVars = new HashSet<>();
        if (nodes == null) return modifiedVars;

        for (ASTNode node : nodes) {
            collectModifiedVariablesFromNode(node, modifiedVars);
        }
        return modifiedVars;
    }

    /**
     * Méthode helper récursive pour collecter les variables modifiées, en distinguant
     * les modifications dans des branches conditionnelles obligatoires vs facultatives
     */
    private static class VariableModificationInfo {
        private final Set<String> alwaysModified; // Modifiées dans TOUS les chemins
        private final Set<String> possiblyModified; // Modifiées dans AU MOINS un chemin

        public VariableModificationInfo() {
            this.alwaysModified = new HashSet<>();
            this.possiblyModified = new HashSet<>();
        }

        public VariableModificationInfo(Set<String> alwaysModified, Set<String> possiblyModified) {
            this.alwaysModified = new HashSet<>(alwaysModified);
            this.possiblyModified = new HashSet<>(possiblyModified);
        }
    }

    /**
     * Collecte les informations sur les variables modifiées dans un nœud, en distinguant
     * les modifications obligatoires vs facultatives (dans des branches conditionnelles)
     */
    private VariableModificationInfo collectVariableModificationInfoFromNode(ASTNode node) {
        VariableModificationInfo info = new VariableModificationInfo();

        if (node == null) return info;

        if (node instanceof AssignNode) {
            AssignNode assign = (AssignNode) node;
            ExpressionNode left = assign.getLeft();
            if (left != null && left.getType() == ExpressionNode.ExpressionType.IDENTIFIER) {
                String varName = left.getValue().toLowerCase();
                info.alwaysModified.add(varName);
                info.possiblyModified.add(varName);
            }
            return info;
        } else if (node instanceof ReadNode) {
            ReadNode read = (ReadNode) node;
            ExpressionNode varExpr = read.getVariable();
            if (varExpr != null && varExpr.getType() == ExpressionNode.ExpressionType.IDENTIFIER) {
                String varName = varExpr.getValue().toLowerCase();
                info.alwaysModified.add(varName);
                info.possiblyModified.add(varName);
            }
            return info;

        } else if (node instanceof IfNode) {
            IfNode ifNode = (IfNode) node;

            // Collecter les modifications dans la branche THEN
            VariableModificationInfo thenInfo = collectVariableModificationInfoFromList(ifNode.getThenBranch());

            // Collecter les modifications dans les branches ELSE IF
            List<VariableModificationInfo> elseIfInfos = new ArrayList<>();
            for (IfNode elseIf : ifNode.getElseIfBranches()) {
                elseIfInfos.add(collectVariableModificationInfoFromNode(elseIf));
            }

            // Collecter les modifications dans la branche ELSE
            VariableModificationInfo elseInfo = collectVariableModificationInfoFromList(ifNode.getElseBranch());

            // Calculer les modifications possibles (au moins un chemin)
            Set<String> possiblyModified = new HashSet<>();
            possiblyModified.addAll(thenInfo.possiblyModified);
            for (VariableModificationInfo ei : elseIfInfos) {
                possiblyModified.addAll(ei.possiblyModified);
            }
            possiblyModified.addAll(elseInfo.possiblyModified);

            // Calculer les modifications toujours présentes dans TOUS les chemins
            Set<String> alwaysModified = new HashSet<>();
            if (!ifNode.getThenBranch().isEmpty() && 
                ifNode.getElseIfBranches().isEmpty() && 
                ifNode.getElseBranch().isEmpty()) {
                // Pas de branche ELSE → la modification n'est pas garantie
                // Les modifications dans la branche THEN sont possibles mais pas toujours présentes
                
                
                // Donc on ne les ajoute pas à alwaysModified
            } else {
                // Intersection de toutes les branches
                Set<String> allBranches = new HashSet<>(thenInfo.alwaysModified);
                for (VariableModificationInfo ei : elseIfInfos) {
                    allBranches.retainAll(ei.alwaysModified);
                }
                allBranches.retainAll(elseInfo.alwaysModified);
                alwaysModified.addAll(allBranches);
            }

            return new VariableModificationInfo(alwaysModified, possiblyModified);

        } else if (node instanceof WhileNode || node instanceof ForNode || node instanceof RepeatNode) {
            // Ne pas analyser les boucles imbriquées pour la modification des variables
            return info;
        }

        return info;
    }

    /**
     * Collecte les informations sur les variables modifiées dans une liste de nœuds
     */
    private VariableModificationInfo collectVariableModificationInfoFromList(List<ASTNode> nodes) {
        VariableModificationInfo info = new VariableModificationInfo();

        if (nodes == null || nodes.isEmpty()) return info;

        // Pour une séquence d'instructions, les modifications sont toujours présentes
        // si chaque instruction est exécutée dans l'ordre
        for (ASTNode instr : nodes) {
            VariableModificationInfo instrInfo = collectVariableModificationInfoFromNode(instr);
            
            // Ajouter les modifications toujours présentes
            info.alwaysModified.addAll(instrInfo.alwaysModified);
            
            // Ajouter les modifications possibles
            info.possiblyModified.addAll(instrInfo.possiblyModified);
        }

        return info;
    }



    /**
     * Méthode helper récursive pour collecter les variables modifiées (version simplifiée)
     */
    private void collectModifiedVariablesFromNode(ASTNode node, Set<String> modifiedVars) {
        if (node == null) return;

        if (node instanceof AssignNode) {
            AssignNode assign = (AssignNode) node;
            ExpressionNode left = assign.getLeft();
            if (left != null && left.getType() == ExpressionNode.ExpressionType.IDENTIFIER) {
                modifiedVars.add(left.getValue().toLowerCase());
            }
        } else if (node instanceof ReadNode) {
            ReadNode read = (ReadNode) node;
            ExpressionNode varExpr = read.getVariable();
            if (varExpr != null && varExpr.getType() == ExpressionNode.ExpressionType.IDENTIFIER) {
                modifiedVars.add(varExpr.getValue().toLowerCase());
            }
        } else if (node instanceof IfNode) {
            IfNode ifNode = (IfNode) node;
            for (ASTNode instr : ifNode.getThenBranch()) {
                collectModifiedVariablesFromNode(instr, modifiedVars);
            }
            for (IfNode elseIf : ifNode.getElseIfBranches()) {
                collectModifiedVariablesFromNode(elseIf, modifiedVars);
            }
            for (ASTNode instr : ifNode.getElseBranch()) {
                collectModifiedVariablesFromNode(instr, modifiedVars);
            }
        } else if (node instanceof WhileNode || node instanceof ForNode || node instanceof RepeatNode) {
            // Ne pas analyser les boucles imbriquées pour éviter les cycles infinis
            // Mais on doit analyser leur corps si ce sont des boucles imbriquées
            if (node instanceof WhileNode) {
                WhileNode whileNode = (WhileNode) node;
                for (ASTNode instr : whileNode.getBody()) {
                    collectModifiedVariablesFromNode(instr, modifiedVars);
                }
            } else if (node instanceof ForNode) {
                ForNode forNode = (ForNode) node;
                for (ASTNode instr : forNode.getBody()) {
                    collectModifiedVariablesFromNode(instr, modifiedVars);
                }
            } else if (node instanceof RepeatNode) {
                RepeatNode repeatNode = (RepeatNode) node;
                for (ASTNode instr : repeatNode.getBody()) {
                    collectModifiedVariablesFromNode(instr, modifiedVars);
                }
            }
        }
    }
    
    /**
     * Vérifie les paramètres des fonctions prédéfinies
     */
    private void checkPredefinedFunctionParams(CallNode callNode) {
        String funcName = callNode.getName().toLowerCase();
        List<ExpressionNode> args = callNode.getArguments();
        
        // Vérification des paramètres pour les fonctions prédéfinies
        switch (funcName) {
            case "arrondi":
                if (args.size() != 1) {
                    checker.addError("Fonction 'arrondi' attend 1 paramètre, mais " + args.size() + " fourni(s)");
                }
                break;
            case "racinecarre":
                if (args.size() != 1) {
                    checker.addError("Fonction 'racinecarre' attend 1 paramètre, mais " + args.size() + " fourni(s)");
                }
                break;
            case "alea":
                if (args.size() != 2) {
                    checker.addError("Fonction 'alea' attend 2 paramètres, mais " + args.size() + " fourni(s)");
                }
                break;
            case "ent":
                if (args.size() != 1) {
                    checker.addError("Fonction 'ent' attend 1 paramètre, mais " + args.size() + " fourni(s)");
                }
                break;
            case "abs":
                if (args.size() != 1) {
                    checker.addError("Fonction 'abs' attend 1 paramètre, mais " + args.size() + " fourni(s)");
                }
                break;
            case "ord":
                if (args.size() != 1) {
                    checker.addError("Fonction 'ord' attend 1 paramètre, mais " + args.size() + " fourni(s)");
                }
                break;
            case "chr":
                if (args.size() != 1) {
                    checker.addError("Fonction 'chr' attend 1 paramètre, mais " + args.size() + " fourni(s)");
                }
                break;
            case "long":
                if (args.size() != 1) {
                    checker.addError("Fonction 'long' attend 1 paramètre, mais " + args.size() + " fourni(s)");
                }
                break;
            case "pos":
                if (args.size() != 2) {
                    checker.addError("Fonction 'pos' attend 2 paramètres, mais " + args.size() + " fourni(s)");
                }
                break;
            case "convch":
                if (args.size() != 1) {
                    checker.addError("Fonction 'convch' attend 1 paramètre, mais " + args.size() + " fourni(s)");
                }
                break;
            case "estnum":
                if (args.size() != 1) {
                    checker.addError("Fonction 'estnum' attend 1 paramètre, mais " + args.size() + " fourni(s)");
                }
                break;
            case "valeur":
                if (args.size() != 1) {
                    checker.addError("Fonction 'valeur' attend 1 paramètre, mais " + args.size() + " fourni(s)");
                }
                break;
            case "sous_chaine":
                if (args.size() != 3) {
                    checker.addError("Fonction 'sous_chaine' attend 3 paramètres, mais " + args.size() + " fourni(s)");
                }
                break;
            case "effacer":
                if (args.size() != 1) {
                    checker.addError("Fonction 'effacer' attend 1 paramètre, mais " + args.size() + " fourni(s)");
                }
                break;
            case "majus":
                if (args.size() != 1) {
                    checker.addError("Fonction 'majus' attend 1 paramètre, mais " + args.size() + " fourni(s)");
                }
                break;
        }
    }
    /**
     * Vérifie la compatibilité des types pour une opération d'addition
     */
    private void checkAdditionTypeCompatibility(ExpressionNode left, ExpressionNode right, int line) {
        if (left == null || right == null) return;
        
        // Déterminer les types réels
        ExpressionNode.ExpressionType leftType = getResolvedType(left);
        ExpressionNode.ExpressionType rightType = getResolvedType(right);
        
        // Vérifier le mélange entier/chaîne
        if ((leftType == ExpressionNode.ExpressionType.NUMBER && 
             rightType == ExpressionNode.ExpressionType.STRING) ||
            (leftType == ExpressionNode.ExpressionType.STRING && 
             rightType == ExpressionNode.ExpressionType.NUMBER)) {
            
            checker.addWarning(line, "TypeWarning", 
                "⚠️ Opération entre entier et chaîne : " + left + " + " + right);
        }
}

/**
 * Résout le type réel d'une expression (suit les variables si nécessaire)
 */
private ExpressionNode.ExpressionType getResolvedType(ExpressionNode expr) {
    if (expr == null) return null;
    
    // Si c'est un identifiant, voir si on connaît sa valeur
    if (expr.getType() == ExpressionNode.ExpressionType.IDENTIFIER) {
        String varName = expr.getValue();
        if (variableValues.containsKey(varName)) {
            ExpressionNode value = variableValues.get(varName);
            if (value != null) {
                return value.getType();
            }
        }
        // Si on ne connaît pas la valeur, on ne peut pas déterminer le type
        return null;
    }
    
    return expr.getType();
}


/**
 * Gère un appel de fonction (vérifie si la fonction existe et visite les arguments).
 * @param callNode Le nœud représentant l'appel de fonction.
 */
private void handleFunctionCall(CallNode callNode) {
    String funcName = callNode.getName();
     System.out.println(">>> Appel de fonction détecté: '" + funcName + "'");
        System.out.println(">>> moduleDeclarations contient: " + checker.moduleDeclarations.keySet());
        System.out.println(">>> isModuleDeclared('" + funcName + "'): " + checker.isModuleDeclared(funcName));
    // Vérifier si la fonction est déclarée
    if (!checker.isModuleDeclared(funcName)) {
        // Éviter les doublons d'erreurs pour la même fonction à la même ligne
        boolean errorAlreadyAdded = false;
        for (AlgoChecker.ErrorInfo error : checker.getErrors()) {
            if (error.line == callNode.getLine() &&
                error.message != null &&
                error.message.contains(funcName)) {
                errorAlreadyAdded = true;
                break;
            }
        }
        if (!errorAlreadyAdded) {
            checker.addError(callNode.getLine(), "CallError",
                "Fonction ou procédure '" + funcName + "' non définie");
        }
    }

    // Visiter les arguments (pour détecter les variables utilisées à l'intérieur)
    for (ExpressionNode arg : callNode.getArguments()) {
        arg.accept(this);
    }
}

/**
 * Vérifie les paramètres d'un appel de fonction (nombre de paramètres).
 * Cette méthode peut être appelée depuis handleFunctionCall ou ailleurs.
 * @param callNode Le nœud représentant l'appel de fonction.
 */
private void checkFunctionCallParams(CallNode callNode) {
    String funcName = callNode.getName().toLowerCase();
    List<ExpressionNode> args = callNode.getArguments();

    // Si c'est une fonction prédéfinie
    if (checker.predefinedFunctions.contains(funcName)) {
        // Appeler votre méthode existante pour vérifier les fonctions prédéfinies
        // Assurez-vous que cette méthode existe ou adaptez-la.
        // checkPredefinedFunctionParams(callNode);
        return;
    }

    // Si c'est une fonction/procédure utilisateur
    Object moduleNode = checker.moduleDeclarations.get(funcName);
    if (moduleNode instanceof FunctionNode) {
        FunctionNode func = (FunctionNode) moduleNode;
        if (func.getParameters().size() != args.size()) {
            checker.addError(callNode.getLine(), "CallError",
                "Fonction '" + funcName + "' attend " +
                func.getParameters().size() + " paramètre(s), mais " +
                args.size() + " fourni(s)");
        }
    } else if (moduleNode instanceof ProcedureNode) {
        ProcedureNode proc = (ProcedureNode) moduleNode;
        if (proc.getParameters().size() != args.size()) {
            checker.addError(callNode.getLine(), "CallError",
                "Procédure '" + funcName + "' attend " +
                proc.getParameters().size() + " paramètre(s), mais " +
                args.size() + " fourni(s)");
        }
    }
}


}
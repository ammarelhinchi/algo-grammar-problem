package parser;

import org.antlr.v4.runtime.*;
import org.antlr.v4.runtime.atn.*;
import org.antlr.v4.runtime.dfa.*;
import org.antlr.v4.runtime.tree.*;
import org.antlr.v4.runtime.misc.*;
import java.util.*;

/**
 * AlgoChecker - Vérificateur complet d'algorithmes en français
 * 
 * Fonctionnalités:
 * - Détection d'erreurs de syntaxe avec messages pédagogiques
 * - Vérification des variables (non initialisées, non utilisées, mots-clés)
 * - Détection des boucles infinies
 * - Détection des erreurs logiques
 */
public class AlgoChecker {
    
     // Représente une erreur avec détails
    public static class ErrorInfo {
        public int line;
        public String type;
        public String message;
        
        public ErrorInfo(int line, String type, String message) {
            this.line = line;
            this.type = type;
            this.message = message;
        }
        
        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (obj == null || getClass() != obj.getClass()) return false;
            ErrorInfo errorInfo = (ErrorInfo) obj;
            return line == errorInfo.line && 
                   type.equals(errorInfo.type) && 
                   message.equals(errorInfo.message);
        }
        
        @Override
        public int hashCode() {
            int result = line;
            result = 31 * result + type.hashCode();
            result = 31 * result + message.hashCode();
            return result;
        }
        
        @Override
        public String toString() {
            if (line > 0) {
                return "Ligne " + line + ": [" + type + "] " + message;
            }
            return "[" + type + "] " + message;
        }
    }
    
    // Représente un warning avec détails
    public static class WarningInfo {
        public int line;
        public String type;
        public String message;
        
        public WarningInfo(int line, String type, String message) {
            this.line = line;
            this.type = type;
            this.message = message;
        }
        
        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (obj == null || getClass() != obj.getClass()) return false;
            WarningInfo warningInfo = (WarningInfo) obj;
            return line == warningInfo.line && 
                   type.equals(warningInfo.type) && 
                   message.equals(warningInfo.message);
        }
        
        @Override
        public int hashCode() {
            int result = line;
            result = 31 * result + type.hashCode();
            result = 31 * result + message.hashCode();
            return result;
        }
        
        @Override
        public String toString() {
            if (line > 0) {
                return "Ligne " + line + ": [" + type + "] " + message;
            }
            return "[" + type + "] " + message;
        }
    }
    
    private List<ErrorInfo> errors = new ArrayList<>();
    private List<WarningInfo> warnings = new ArrayList<>();
    private ProgramNode programNode;
    private ASTStaticAnalyzer analyzer;
    
    /**
     * Get the list of errors (for ASTStaticAnalyzer to check for duplicates)
     */
    public List<ErrorInfo> getErrors() {
        return errors;
    }
    
    /**
     * Get the list of warnings
     */
    public List<WarningInfo> getWarnings() {
        return warnings;
    }
    
    /**
     * Get the parsed program node (AST)
     */
    public ProgramNode getProgramNode() {
        return programNode;
    }
    private Map<String, Boolean> initializedVariables = new HashMap<>();
    private Map<String, Boolean> usedVariables = new HashMap<>();
    protected Set<String> declaredVariables = new HashSet<>();
    private Set<String> declaredArrays = new HashSet<>();
    private List<String> loopVariables = new ArrayList<>();
    private boolean inLoop = false;
    private boolean inCondition = false;
    private boolean hasReturnStatement = false;
    protected Set<String> predefinedFunctions = new HashSet<>();
    protected Map<String, Object> moduleDeclarations = new HashMap<>();
    
    /**
     * Ajouter une erreur (version compatible avec l'ancien code)
     */
    public void addError(String message) {
        ErrorInfo error = new ErrorInfo(0, "SyntaxError", message);
        if (!errors.contains(error)) {
            errors.add(error);
        }
    }
    
    /**
     * Ajouter une erreur
     */
    public void addError(int line, String type, String message) {
        ErrorInfo error = new ErrorInfo(line, type, message);
        if (!errors.contains(error)) {
            errors.add(error);
        }
    }
    
    /**
     * Ajouter une erreur sans type spécifique (défaut à SyntaxError)
     */
    public void addError(int line, String message) {
        ErrorInfo error = new ErrorInfo(line, "SyntaxError", message);
        if (!errors.contains(error)) {
            errors.add(error);
        }
    }
    
    /**
     * Ajouter un warning (version compatible avec l'ancien code)
     */
    public void addWarning(String message) {
        WarningInfo warning = new WarningInfo(0, "Warning", message);
        if (!warnings.contains(warning)) {
            warnings.add(warning);
        }
    }
    
    /**
     * Ajouter un warning
     */
    public void addWarning(int line, String type, String message) {
        WarningInfo warning = new WarningInfo(line, type, message);
        if (!warnings.contains(warning)) {
            warnings.add(warning);
        }
    }
    
    /**
     * Ajouter un warning sans type spécifique
     */
    public void addWarning(int line, String message) {
        WarningInfo warning = new WarningInfo(line, "Warning", message);
        if (!warnings.contains(warning)) {
            warnings.add(warning);
        }
    }
    
    public AlgoChecker() {
        // Initialiser les mots-clés réservés
        String[] keywords = {
            "algorithme", "debut", "fin",
            "si", "alors", "sinon", "finsi",
            "selon", "finselon",
            "pour", "faire", "finpour", "pas",
            "tantque", "fintantque",
            "répéter", "jusqua",
            "fonction", "retourner", "procedure",
            "et", "ou", "non",
            "div", "mod",
            "vrai", "faux"
        };
        for (String kw : keywords) {
            declaredVariables.add(kw.toLowerCase());
        }
        
        // Initialiser les fonctions prédéfinies
        String[] functions = {
            "arrondi", "racinecarre", "alea", "ent", "abs",
            "ord", "chr",
            "long", "pos", "convch", "estnum", "valeur", "sous_chaine", "effacer", "majus"
        };
        for (String func : functions) {
            predefinedFunctions.add(func.toLowerCase());
        }
    }
    
     /**
     * Analyser et vérifier un algorithme
     */
    public Map<String, Object> check(String code) {
        errors.clear();
        warnings.clear();
        initializedVariables.clear();
        usedVariables.clear();
        declaredVariables.clear();
        declaredArrays.clear();
        loopVariables.clear();
        moduleDeclarations.clear();
        inLoop = false;
        inCondition = false;
        hasReturnStatement = false;
        
        ProgramNode ast = null;
        
        try {
            CharStream charStream = CharStreams.fromString(code);
            AlgoGrammarLexer lexer = new AlgoGrammarLexer(charStream);
            
            // Gestion des erreurs de lexing
            lexer.removeErrorListeners();
            lexer.addErrorListener(new LexerErrorListener() {
                @Override
                public void syntaxError(Recognizer<?, ?> recognizer, Object offendingSymbol,
                        int line, int charPositionInLine, String msg, RecognitionException e) {
                    addSyntaxError(line, charPositionInLine, msg);
                }
            });
            
            CommonTokenStream tokens = new CommonTokenStream(lexer);
            AlgoGrammarParser parser = new AlgoGrammarParser(tokens);
            
            // Gestion des erreurs de parsing
            parser.removeErrorListeners();
            parser.addErrorListener(new ParserErrorListener() {
                @Override
                public void syntaxError(Recognizer<?, ?> recognizer, Object offendingSymbol,
                        int line, int charPositionInLine, String msg, RecognitionException e) {
                    addParserError(line, charPositionInLine, msg);
                }
            });
            
            // Parser et construire l'AST
            ParseTree parseTree = parser.programme();
            
            // Convertir Parse Tree en AST
            ASTBuilder astBuilder = new ASTBuilder(tokens);
            ParseTreeWalker walker = new ParseTreeWalker();
            walker.walk(astBuilder, parseTree);
            ast = astBuilder.getRootNode();
            programNode = ast;
            

            
             // Analyse statique sur l'AST
            ASTStaticAnalyzer analyzer = new ASTStaticAnalyzer(this);
            ast.accept(analyzer);
            
            // Stockage de l'analyzer pour l'utiliser plus tard
            this.analyzer = analyzer;
            
            // Vérifications supplémentaires
            checkInfiniteLoops();
            checkLogicErrors();
            checkUninitializedVariables();
            checkUnusedVariables();
            
        } catch (Exception e) {
            errors.add(new ErrorInfo(0, "RuntimeError", "Erreur lors de l'analyse: " + e.getMessage()));
        }
        
        // Construire le résultat
        Map<String, Object> result = new HashMap<>();
        result.put("success", errors.isEmpty());
        result.put("errors", errors);
        result.put("warnings", warnings);
        
        // Filtrer les variables déclarées pour exclure les mots-clés et les fonctions prédéfinies
        List<Map<String, Object>> filteredVariables = new ArrayList<>();
        for (String var : declaredVariables) {
            if (!isKeyword(var) && !predefinedFunctions.contains(var)) {
                Map<String, Object> variableInfo = new HashMap<>();
                variableInfo.put("nom", var);
                
                // Détection de type basée sur la valeur initiale
                String type = "Entier"; // Défaut
                if (this.analyzer != null) {
                    // Récupérer la valeur initiale de la variable depuis l'analyse statique
                    Map<String, ExpressionNode> variableValues = this.analyzer.getVariableValues();
                    if (variableValues.containsKey(var)) {
                        ExpressionNode value = variableValues.get(var);
                        if (value != null) {
                            // Détecter le type de la valeur initiale
                            if (value.getType() == ExpressionNode.ExpressionType.STRING) {
                                type = "Chaîne";
                            } else if (value.getType() == ExpressionNode.ExpressionType.NUMBER) {
                                type = "Entier";
                            } else if (value.getType() == ExpressionNode.ExpressionType.FUNCTION_CALL) {
                                // Détecter le type de retour des fonctions prédéfinies
                                String functionName = value.getFunctionCall().getName().toLowerCase();
                                if (functionName.equals("long")) {
                                    type = "Entier";
                                } else if (functionName.equals("sous_chaine")) {
                                    type = "Chaîne";
                                }
                            }
                        }
                    }
                }
                
                variableInfo.put("type", type);
                filteredVariables.add(variableInfo);
            }
        }

        // Ajouter les tableaux
        List<Map<String, Object>> filteredArrays = new ArrayList<>();
        for (String arr : declaredArrays) {
            if (!isKeyword(arr) && !predefinedFunctions.contains(arr)) {
                Map<String, Object> arrayInfo = new HashMap<>();
                arrayInfo.put("nom", arr);
                arrayInfo.put("type", "Tableau");
                arrayInfo.put("taille", "?"); // Défaut, à améliorer avec détection de taille
                arrayInfo.put("element_type", "Entier"); // Défaut
                filteredVariables.add(arrayInfo);
            }
        }

        result.put("variables", filteredVariables);
        result.put("arrays", declaredArrays);
        
        // Détecter les modules (fonctions/procédures)
        List<Map<String, Object>> modules = new ArrayList<>();
        if (!moduleDeclarations.isEmpty()) {
            for (Map.Entry<String, Object> entry : moduleDeclarations.entrySet()) {
                Map<String, Object> moduleInfo = new HashMap<>();
                moduleInfo.put("nom", entry.getKey());
                if (entry.getValue() instanceof FunctionNode) {
                    moduleInfo.put("type", "Fonction");
                } else if (entry.getValue() instanceof ProcedureNode) {
                    moduleInfo.put("type", "Procédure");
                }
                modules.add(moduleInfo);
            }
        }
        result.put("modules", modules);
        result.put("hasModules", !modules.isEmpty());
        
        result.put("initializedVariables", initializedVariables);
        result.put("usedVariables", usedVariables);
        
        return result;
    }
    
    /**
     * Ajouter une erreur de syntaxe avec message pédagogique
     */
    private void addSyntaxError(int line, int charPositionInLine, String msg) {
        String pedagogicalMsg = convertToPedagogicalMessage(msg);
        errors.add(new ErrorInfo(line, "SyntaxError", pedagogicalMsg));
    }
    
    /**
     * Ajouter une erreur de parsing avec message pédagogique
     */
    private void addParserError(int line, int charPositionInLine, String msg) {
        String pedagogicalMsg = convertToPedagogicalMessage(msg);
        errors.add(new ErrorInfo(line, "SyntaxError", pedagogicalMsg));
    }
    
    /**
     * Convertir un message d'erreur ANTLR en message pédagogique
     */
    private String convertToPedagogicalMessage(String msg) {
        String lowerMsg = msg.toLowerCase();
        
        if (lowerMsg.contains("missing")) {
            if (lowerMsg.contains("'fin'")) {
                return "❌ Mot-clé 'FIN' manquant : votre algorithme doit se terminer par 'FIN'. 💡 Conseil : vérifiez la structure de votre algorithme";
            }
            if (lowerMsg.contains("'debut'")) {
                return "❌ Mot-clé 'DEBUT' manquant : les instructions doivent être entre 'DEBUT' et 'FIN'. 💡 Conseil : structure de base : ALGORITHME nom; DEBUT ... FIN";
            }
            if (lowerMsg.contains("'finsi'")) {
                return "❌ Mot-clé 'FINSI' manquant : chaque condition 'SI' doit se terminer par 'FINSI'. 💡 Conseil : structure complète : SI condition ALORS ... FINSI";
            }
            if (lowerMsg.contains("'finpour'")) {
                return "❌ Mot-clé 'FINPOUR' manquant : chaque boucle 'POUR' doit se terminer par 'FINPOUR'. 💡 Conseil : structure complète : POUR i DE 1 À 10 FAIRE ... FINPOUR";
            }
            if (lowerMsg.contains("'fintantque'")) {
                return "❌ Mot-clé 'FINTANTQUE' manquant : chaque boucle 'TANTQUE' doit se terminer par 'FINTANTQUE'. 💡 Conseil : structure complète : TANT QUE condition FAIRE ... FINTANTQUE";
            }
            if (lowerMsg.contains("')'")) {
                return "❌ Parenthèse fermante manquante : vérifiez que toutes vos parenthèses sont fermées. 💡 Conseil : chaque '(' doit correspondre à un ')'";
            }
            if (lowerMsg.contains("'alors'")) {
                return "❌ Mot-clé 'ALORS' manquant après la condition du SI. 💡 Conseil : écrire la structure complète : SI condition ALORS";
            }
            if (lowerMsg.contains("'faire'")) {
                return "❌ Mot-clé 'FAIRE' manquant après la condition de la boucle. 💡 Conseil : écrire 'POUR ... FAIRE' ou 'TANT QUE ... FAIRE'";
            }
        }
        
        if (lowerMsg.contains("extraneous")) {
            if (lowerMsg.contains("'fin'")) {
                return "❌ 'FIN' inattendu : assurez-vous que toutes les structures sont correctement fermées. 💡 Conseil : vérifiez l'imbrication des conditions et boucles";
            }
            return "❌ Symbole inattendu détecté. 💡 Conseil : vérifier la syntaxe autour de l'erreur";
        }
        
        if (lowerMsg.contains("mismatched")) {
            if (lowerMsg.contains("expecting 'alors'")) {
                return "❌ Mot-clé 'ALORS' manquant après la condition du SI. 💡 Conseil : écrire la structure complète : SI condition ALORS";
            } else if (lowerMsg.contains("expecting 'faire'")) {
                return "❌ Mot-clé 'FAIRE' manquant après la condition de la boucle. 💡 Conseil : écrire 'POUR ... FAIRE' ou 'TANT QUE ... FAIRE'";
            } else if (lowerMsg.contains("expecting 'fin'")) {
                return "❌ Mot-clé 'FIN' manquant pour fermer une structure. 💡 Conseil : vérifier les structures SI, POUR, TANT QUE, FONCTION ou PROCÉDURE";
            } else {
                return "❌ Erreur de structure : vérifiez l'imbrication de vos conditions et boucles. 💡 Conseil : vérifiez les structures SI, POUR, TANT QUE";
            }
        }
        
        if (lowerMsg.contains("no viable alternative")) {
            return "❌ Syntaxe incorrecte. 💡 Conseil : vérifier la structure de l'algorithme";
        }
        
        if (lowerMsg.contains("token recognition")) {
            return "❌ Caractère non reconnu. 💡 Conseil : vérifier les caractères spéciaux ou les accents";
        }
        
        // Message générique
        return "❌ Erreur de syntaxe : " + msg + " 💡 Conseil : vérifier la syntaxe";
    }
    
    /**
     * Vérifier les boucles infinies
     */
    private void checkInfiniteLoops() {
        // Cette méthode sera implémentée avec l'analyse du walker
    }
    
    /**
     * Vérifier les erreurs logiques
     */
    private void checkLogicErrors() {
        // Conditions toujours vraies
        for (String var : initializedVariables.keySet()) {
            if (initializedVariables.get(var) == Boolean.TRUE) {
                // Vérifier si la variable est utilisée dans une condition toujours vraie
            }
        }
    }
    
    /**
     * Enregistrer une variable déclarée
     */
    public void registerVariable(String varName) {
        declaredVariables.add(varName.toLowerCase());
        initializedVariables.put(varName, false);
    }
    
    /**
     * Enregistrer un tableau déclaré
     */
    public void registerArray(String arrayName) {
        declaredArrays.add(arrayName.toLowerCase());
    }
    
    /**
     * Marquer une variable comme initialisée
     */
    public void initializeVariable(String varName) {
        String lowerName = varName.toLowerCase();
        if (declaredVariables.contains(lowerName) || declaredArrays.contains(lowerName)) {
            initializedVariables.put(lowerName, true);
        }
    }
    
    /**
     * Marquer une variable comme utilisée (version compatible avec l'ancien code)
     */
    public void useVariable(String varName) {
        useVariable(varName, 0);
    }
    
    /**
     * Marquer une variable comme utilisée
     */
    public void useVariable(String varName, int line) {
        String lowerName = varName.toLowerCase();
        
        // Ignorer les fonctions prédéfinies
        if (predefinedFunctions.contains(lowerName)) {
            return;
        }
        
        usedVariables.put(lowerName, true);
    }
    
    /**
     * Vérifier si un identifiant est un mot-clé
     */
    public  boolean isKeyword(String id) {
        String[] keywords = {
            "algorithme", "debut", "fin",
            "si", "alors", "sinon", "finsi",
            "selon", "finselon",
            "pour", "faire", "finpour", "pas",
            "tantque", "fintantque",
            "répéter", "jusqua",
            "fonction", "retourner", "procedure",
            "et", "ou", "non",
            "div", "mod",
            "vrai", "faux"
        };
        for (String kw : keywords) {
            if (kw.equals(id)) return true;
        }
        return false;
    }
    
    /**
     * Vérifier les variables non initialisées à la fin
     */
    public void checkUninitializedVariables() {
        for (String var : initializedVariables.keySet()) {
            if (initializedVariables.get(var) == Boolean.FALSE && usedVariables.get(var) == Boolean.TRUE) {
                // Note: We don't have line number for this check - use 0 as default
                addWarning(0, "SemanticError", "Variable '" + var + "' utilisée mais non initialisée.");
            }
        }
    }
    
    /**
     * Vérifier les variables non utilisées
     */
    public void checkUnusedVariables() {
        for (String var : declaredVariables) {
            if (!isKeyword(var) && (usedVariables.get(var) == null || !usedVariables.get(var))) {
                // Note: We don't have line number for this check - use 0 as default
                addWarning(0, "Warning", "Variable '" + var + "' déclarée mais non utilisée.");
            }
        }
    }
    
    /**
     * Début d'une boucle
     */
    public void enterLoop() {
        inLoop = true;
    }
    
    /**
     * Fin d'une boucle
     */
    public void exitLoop() {
        inLoop = false;
    }
    
    /**
     * Début d'une condition
     */
    public void enterCondition() {
        inCondition = true;
    }
    
    /**
     * Fin d'une condition
     */
    public void exitCondition() {
        inCondition = false;
    }
    
    /**
     * Enregistrer une variable de boucle
     */
    public void registerLoopVariable(String varName) {
        String lowerName = varName.toLowerCase();
        loopVariables.add(lowerName);
        declaredVariables.add(lowerName); // Also add to declared variables to avoid "not declared" error
    }
    
    /**
     * Vérifier si une variable est une variable de boucle
     */
    public boolean isLoopVariable(String varName) {
        return loopVariables.contains(varName.toLowerCase());
    }
    
    /**
     * Ajouter une déclaration de module (fonction ou procédure)
     */
    public void addModuleDeclaration(String moduleName, Object moduleNode) {
        moduleDeclarations.put(moduleName.toLowerCase(), moduleNode);
    }
    
    /**
     * Vérifier si un module est déclaré
     */
    public boolean isModuleDeclared(String moduleName) {
        return moduleDeclarations.containsKey(moduleName.toLowerCase()) || predefinedFunctions.contains(moduleName.toLowerCase());
    }
    
    /**
     * Enregistrer un appel de module
     */
    public void registerModuleCall(String moduleName) {
        // À implémenter pour la vérification des modules
    }
    
    /**
     * Obtenir le résultat au format JSON strict
     */
    public String toJSON() {
        StringBuilder json = new StringBuilder();
        json.append("{\n");
        json.append("  \"success\": ").append(errors.isEmpty()).append(",\n");
        json.append("  \"errors\": [\n");
        for (int i = 0; i < errors.size(); i++) {
            ErrorInfo error = errors.get(i);
            json.append("    {\n");
            json.append("      \"line\": ").append(error.line).append(",\n");
            json.append("      \"type\": \"").append(error.type).append("\",\n");
            json.append("      \"message\": \"").append(escapeJSON(error.message)).append("\"\n");
            json.append("    }");
            if (i < errors.size() - 1) json.append(",");
            json.append("\n");
        }
        json.append("  ],\n");
        json.append("  \"warnings\": [\n");
        for (int i = 0; i < warnings.size(); i++) {
            WarningInfo warning = warnings.get(i);
            json.append("    {\n");
            json.append("      \"line\": ").append(warning.line).append(",\n");
            json.append("      \"type\": \"").append(warning.type).append("\",\n");
            json.append("      \"message\": \"").append(escapeJSON(warning.message)).append("\"\n");
            json.append("    }");
            if (i < warnings.size() - 1) json.append(",");
            json.append("\n");
        }
        json.append("  ],\n");
        
        // Filtrer les variables déclarées pour exclure les mots-clés et les fonctions prédéfinies
        List<String> filteredVariables = new ArrayList<>();
        for (String var : declaredVariables) {
            if (!isKeyword(var) && !predefinedFunctions.contains(var)) {
                filteredVariables.add(var);
            }
        }
        json.append("  \"variables\": [\n");
        for (int i = 0; i < filteredVariables.size(); i++) {
            String varName = filteredVariables.get(i);
            String type = "Entier";
            
            if (this.analyzer != null) {
                Map<String, ExpressionNode> variableValues = this.analyzer.getVariableValues();
                if (variableValues.containsKey(varName)) {
                    ExpressionNode value = variableValues.get(varName);
                    if (value != null) {
                        if (value.getType() == ExpressionNode.ExpressionType.STRING) {
                            type = "Chaîne";
                        } else if (value.getType() == ExpressionNode.ExpressionType.NUMBER) {
                            type = "Entier";
                        } else if (value.getType() == ExpressionNode.ExpressionType.FUNCTION_CALL) {
                            String functionName = value.getFunctionCall().getName().toLowerCase();
                            if (functionName.equals("long")) {
                                type = "Entier";
                            } else if (functionName.equals("sous_chaine")) {
                                type = "Chaîne";
                            }
                        }
                    }
                }
            }
            
            json.append("    {\"nom\": \"").append(varName).append("\", \"type\": \"").append(type).append("\"}");
            if (i < filteredVariables.size() - 1) json.append(",");
            json.append("\n");
        }
        json.append("  ],\n");
        
        // Ajouter les tableaux déclarés
        json.append("  \"arrays\": [\n");
        List<String> declaredArraysList = new ArrayList<>(declaredArrays);
        for (int i = 0; i < declaredArraysList.size(); i++) {
            json.append("    \"").append(declaredArraysList.get(i)).append("\"");
            if (i < declaredArraysList.size() - 1) json.append(",");
            json.append("\n");
        }
        json.append("  ],\n");
        
        // Ajouter les modules avec leur type (Fonction ou Procédure)
        json.append("  \"modules\": [\n");
        int i = 0;
        for (Map.Entry<String, Object> entry : moduleDeclarations.entrySet()) {
            String moduleName = entry.getKey();
            String moduleType = (entry.getValue() instanceof FunctionNode) ? "Fonction" : "Procédure";
            json.append("    {\n");
            json.append("      \"name\": \"").append(moduleName).append("\",\n");
            json.append("      \"type\": \"").append(moduleType).append("\"\n");
            json.append("    }");
            if (i < moduleDeclarations.size() - 1) json.append(",");
            json.append("\n");
            i++;
        }
        json.append("  ],\n");
        
        // Ajouter les types (pour l'instant vide, à implémenter si nécessaire)
        json.append("  \"types\": []\n");
        
        json.append("}");
        return json.toString();
    }
    
    /**
     * Échapper les caractères spéciaux pour JSON
     */
    private String escapeJSON(String str) {
        return str.replace("\\", "\\\\")
                  .replace("\"", "\\\"")
                  .replace("\n", "\\n")
                  .replace("\r", "\\r")
                  .replace("\t", "\\t");
    }
    
    /**
     * Listener pour les erreurs de lexing
     */
    abstract class LexerErrorListener implements ANTLRErrorListener {
        @Override
        public void syntaxError(Recognizer<?, ?> recognizer, Object offendingSymbol,
                int line, int charPositionInLine, String msg, RecognitionException e) {
            addSyntaxError(line, charPositionInLine, msg);
        }
        
        @Override
        public void reportAmbiguity(Parser recognizer, DFA dfa, int startIndex, int stopIndex,
                boolean exact, BitSet ambigAlts, ATNConfigSet configs) {}
        
        @Override
        public void reportAttemptingFullContext(Parser recognizer, DFA dfa, int startIndex,
                int stopIndex, BitSet forcedAlts, ATNConfigSet configs) {}
        
        @Override
        public void reportContextSensitivity(Parser recognizer, DFA dfa, int startIndex,
                int stopIndex, int decision, ATNConfigSet configs) {}
    }
    
    /**
     * Listener pour les erreurs de parsing
     */
    abstract class ParserErrorListener implements ANTLRErrorListener {
        @Override
        public void syntaxError(Recognizer<?, ?> recognizer, Object offendingSymbol,
                int line, int charPositionInLine, String msg, RecognitionException e) {
            addParserError(line, charPositionInLine, msg);
        }
        
        @Override
        public void reportAmbiguity(Parser recognizer, DFA dfa, int startIndex, int stopIndex,
                boolean exact, BitSet ambigAlts, ATNConfigSet configs) {}
        
        @Override
        public void reportAttemptingFullContext(Parser recognizer, DFA dfa, int startIndex,
                int stopIndex, BitSet forcedAlts, ATNConfigSet configs) {}
        
        @Override
        public void reportContextSensitivity(Parser recognizer, DFA dfa, int startIndex,
                int stopIndex, int decision, ATNConfigSet configs) {}
    }
    
    /**
    
    /**
 * Point d'entrée principal
 */
    public static void main(String[] args) {
        if (args.length < 1) {
            System.out.println("{\"errors\": [\"Fichier de code manquant.\"]}");
            System.exit(1);
        }
        
        try {
            String code = new String(java.nio.file.Files.readAllBytes(
                java.nio.file.Paths.get(args[0])));
            
            AlgoChecker checker = new AlgoChecker();
            Map<String, Object> result = checker.check(code);
            
            System.out.println(checker.toJSON());
            
        } catch (Exception e) {
            System.out.println("{\"errors\": [\"Erreur lors de l'analyse: " + 
                e.getMessage().replace("\"", "\\\"") + "\"]}");
            System.exit(1);
        }
    }
}

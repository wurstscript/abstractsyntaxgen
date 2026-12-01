package asg.grammars;

import asg.asts.FileGenerator;
import asg.asts.ast.Program;
import asg.grammars.ast.GrammarFile;
import asg.grammars.ast.ProdAlternative;
import asg.grammars.ast.Rule;

public class GrammarTranslation {

	private final GrammarFile grammar;
	private final StringBuilder sb = new StringBuilder();
	private final Program prog;
	private FileGenerator fileGenerator;
	
	public GrammarTranslation(FileGenerator fileGenerator, GrammarFile g, Program prog) {
		this.fileGenerator = fileGenerator;
		this.grammar = g;
		this.prog = prog;
		this.grammar.program = prog;
	}

	public void translate() {
		sb.append(FileGenerator.PARSEQ_COMMENT + "\n\n");
		sb.append("grammar ").append(prog.getFactoryName()).append(";\n\n");
		
		for (Rule r : grammar.rules) {
			translateRule(r);
		}
		fileGenerator.createFile(prog.getFactoryName() + ".g4", sb);
	}

	private void translateRule(Rule r) {
		sb.append(r.name);
		if (!r.returnType.equals("void")) {
			var definition = prog.getElement(r.returnType);
			String type = definition == null ? r.returnType : definition.getName(prog.getTypePrefix());
			sb.append(" returns [").append(type).append(" result] ");
		}
		sb.append(":\n");
		if (r.production instanceof ProdAlternative alternatives) {
			alternatives.printAlternatives(sb);
		} else {
			r.production.print(sb);
		}
		sb.append(";\n\n");
	}

	public void print(String s) {
		sb.append(s);
	}
	
	

}

package no.hvl.projectparmorel.qlearning.bpmn;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.List;

import org.eclipse.emf.ecore.EObject;

import no.hvl.projectparmorel.qlearning.Action;
import no.hvl.projectparmorel.qlearning.Error;
import no.hvl.projectparmorel.qlearning.knowledge.Knowledge;

/**
 * For every BPMN model in a folder, prints which actions from the common pool turn
 * out to repair each error, and saves the result of each of them. The folder is the
 * first argument, the test models by default, and the results are saved in the second,
 * fixed/g3-actions by default. No learning is involved.
 */
public class BpmnTryG3Actions {

	public static void main(String[] args) throws IOException {
		File folder = new File(args.length > 0 ? args[0] : BpmnTestModels.FOLDER);
		File results = new File(args.length > 1 ? args[1] : "fixed/g3-actions");
		File[] files = folder.listFiles((dir, name) -> name.endsWith(".bpmn"));
		if (files == null) {
			System.err.println("Not a folder: " + folder.getAbsolutePath());
			return;
		}
		Arrays.sort(files);
		results.mkdirs();

		for (File file : files) {
			tryActionsOn(file, results);
		}
	}

	private static void tryActionsOn(File file, File results) throws IOException {
		BpmnModel original = BpmnTestModels.load(file);
		List<Error> errors = extractErrors(original);
		System.out.println(file.getName() + ": " + errors.size() + " error(s)");

		Knowledge knowledge = new Knowledge();
		List<Action> pool = new BpmnActionExtractor().extractActionsNotInQTableFor(knowledge.getQTable(), errors);
		BpmnModelProcessor processor = new BpmnModelProcessor(knowledge);
		processor.initializeQTableForErrorsInModel(original);

		for (Error error : errors) {
			System.out.println("  Error " + error.getCode() + ", pool of " + pool.size() + " actions. These repair it:");
			for (int contextId = 0; contextId < error.getContexts().size(); contextId++) {
				for (Action action : pool) {
					if (knowledge.getQTable().containsActionForErrorAndContext(error.getCode(), contextId,
							action.getId())) {
						saveResult(file, results, processor, error, action, contextId);
					}
				}
			}
		}
	}

	private static void saveResult(File file, File results, BpmnModelProcessor processor, Error error, Action action,
			int contextId) throws IOException {
		String name = file.getName().replace(".bpmn", "") + "-" + error.getCode() + "-" + action.getName() + "-context"
				+ contextId + ".bpmn";
		File result = new File(results, name);
		Files.copy(file.toPath(), result.toPath(), StandardCopyOption.REPLACE_EXISTING);

		BpmnModel model = BpmnTestModels.load(result);
		action = new BpmnAction(action.getId(), action.getName(), action.getMethod(), contextId);
		processor.tryApplyAction(error, action, model);
		model.save();

		String context = ((EObject) error.getContexts().get(contextId)).eClass().getName();
		System.out.println("    " + action.getName() + " on context " + contextId + " (" + context
				+ ") -> errors left in saved file: " + extractErrors(BpmnTestModels.load(result)).size());
		System.out.println("      " + BpmnRepairCheck.describe(BpmnTestModels.load(file), BpmnTestModels.load(result)));
	}

	private static List<Error> extractErrors(BpmnModel model) {
		return new BpmnErrorExtractor().extractErrorsFrom(model.getRepresentation(), true);
	}
}

package no.hvl.projectparmorel.qlearning.bpmn;

import java.io.File;
import java.util.Arrays;
import java.util.List;

import no.hvl.projectparmorel.qlearning.Error;

/**
 * Prints the G3 errors detected in every BPMN model in a folder, without
 * repairing them. The folder is the first argument, the test models by default.
 */
public class BpmnDetectG3 {

	public static void main(String[] args) {
		File folder = new File(args.length > 0 ? args[0] : BpmnTestModels.FOLDER);
		File[] files = folder.listFiles((dir, name) -> name.endsWith(".bpmn"));
		if (files == null) {
			System.err.println("Not a folder: " + folder.getAbsolutePath());
			return;
		}
		Arrays.sort(files);

		for (File file : files) {
			BpmnModel model = BpmnTestModels.load(file);

			List<Error> errors = new BpmnErrorExtractor().extractErrorsFrom(model.getRepresentation(), true);
			System.out.println(file.getName() + ": " + errors.size() + " error(s)");
			for (Error error : errors) {
				System.out.println("    " + error.getCode() + "  " + error.getMessage());
			}
		}
	}
}

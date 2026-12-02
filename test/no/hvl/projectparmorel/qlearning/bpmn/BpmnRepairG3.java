package no.hvl.projectparmorel.qlearning.bpmn;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.LogManager;
import java.util.stream.Collectors;

import no.hvl.projectparmorel.exceptions.NoErrorsInModelException;
import no.hvl.projectparmorel.qlearning.QSolution;
import no.hvl.projectparmorel.qlearning.reward.PreferenceOption;

/**
 * Repairs every BPMN model in a folder with Q-learning, once for each set of
 * preferences and without knowledge from before, and prints and saves the best
 * solutions. The folder is the first argument, the test models by default, and the
 * solutions are saved in the second, fixed/g3-repaired by default.
 */
public class BpmnRepairG3 {

	public static void main(String[] args) throws Exception {
		LogManager.getLogManager().reset();
		File folder = new File(args.length > 0 ? args[0] : BpmnTestModels.FOLDER);
		Path results = new File(args.length > 1 ? args[1] : "fixed/g3-repaired").toPath();
		File[] files = folder.listFiles((dir, name) -> name.endsWith(".bpmn"));
		if (files == null) {
			System.err.println("Not a folder: " + folder.getAbsolutePath());
			return;
		}
		Arrays.sort(files);

		Map<String, List<PreferenceOption>> preferences = new LinkedHashMap<>();
		preferences.put("none", Arrays.asList());
		preferences.put("punish-deletion", Arrays.asList(PreferenceOption.PUNISH_DELETION));
		preferences.put("short-and-punish-deletion",
				Arrays.asList(PreferenceOption.SHORT_SEQUENCES_OF_ACTIONS, PreferenceOption.PUNISH_DELETION));
		preferences.put("long-and-punish-deletion",
				Arrays.asList(PreferenceOption.LONG_SEQUENCES_OF_ACTIONS, PreferenceOption.PUNISH_DELETION));

		try (IsolatedKnowledge knowledge = new IsolatedKnowledge()) {
			for (String name : preferences.keySet()) {
				System.out.println("Preferences: " + name);
				for (File file : files) {
					knowledge.clear();
					repair(file, preferences.get(name), Files.createDirectories(results.resolve(name)));
				}
			}
		}
	}

	private static void repair(File original, List<PreferenceOption> preferences, Path results) throws Exception {
		// The algorithm creates files next to the folder of the model.
		Path models = Files.createDirectories(Files.createTempDirectory("g3").resolve("models"));
		File file = Files.copy(original.toPath(), models.resolve(original.getName())).toFile();
		BpmnQModelFixer fixer = new BpmnQModelFixer(preferences);
		try {
			QSolution best = (QSolution) fixer.fixModel(file);
			int errors = new BpmnErrorExtractor()
					.extractErrorsFrom(BpmnTestModels.load(best.getModel()).getRepresentation(), true).size();
			String sequence = best.getSequence().stream()
					.map(applied -> applied.getAction().getName() + "@" + applied.getAction().getContextId())
					.collect(Collectors.joining(", "));
			System.out.println("  " + original.getName() + ": errors left " + errors + ", weight " + best.getWeight()
					+ ", " + fixer.getPossibleSolutions().size() + " solution(s), best: " + sequence);
			Files.copy(best.getModel().toPath(), results.resolve(original.getName()),
					StandardCopyOption.REPLACE_EXISTING);
		} catch (NoErrorsInModelException e) {
			System.out.println("  " + original.getName() + ": no errors to repair");
		}
	}
}

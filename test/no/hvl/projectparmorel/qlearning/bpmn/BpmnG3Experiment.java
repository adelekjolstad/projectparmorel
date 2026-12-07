package no.hvl.projectparmorel.qlearning.bpmn;

import java.io.File;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.LogManager;
import java.util.stream.Collectors;

import no.hvl.projectparmorel.exceptions.NoErrorsInModelException;
import no.hvl.projectparmorel.qlearning.ModelType;
import no.hvl.projectparmorel.qlearning.QSolution;
import no.hvl.projectparmorel.qlearning.reward.PreferenceOption;

/**
 * Repairs every model in the given folders many times with each set of
 * preferences, without knowledge from before, and writes one line per run to a
 * CSV file. The arguments are optional: the CSV file, the number of runs and the
 * folders. By default the test models and scenarios are repaired 20 times each
 * and written to fixed/g3-testing/runs-latest.csv, with the root of
 * ParmorelRunnable as the working directory.
 */
public class BpmnG3Experiment {

	public static void main(String[] args) throws Exception {
		LogManager.getLogManager().reset();
		File output = new File(args.length > 0 ? args[0] : "fixed/g3-testing/runs-latest.csv").getAbsoluteFile();
		int runs = args.length > 1 ? Integer.parseInt(args[1]) : 20;
		String[] folders = args.length > 2 ? Arrays.copyOfRange(args, 2, args.length)
				: new String[] { BpmnTestModels.FOLDER, BpmnTestModels.FOLDER + "/scenarios" };
		Files.createDirectories(output.getParentFile().toPath());

		Map<String, List<PreferenceOption>> preferences = new LinkedHashMap<>();
		preferences.put("none", Arrays.asList());
		for (PreferenceOption option : Arrays.asList(PreferenceOption.SHORT_SEQUENCES_OF_ACTIONS,
				PreferenceOption.LONG_SEQUENCES_OF_ACTIONS, PreferenceOption.PUNISH_DELETION,
				PreferenceOption.REPAIR_HIGH_IN_CONTEXT_HIERARCHY, PreferenceOption.REPAIR_LOW_IN_CONTEXT_HIERARCHY,
				PreferenceOption.PUNISH_MODIFICATION_OF_MODEL, PreferenceOption.REWARD_MODIFICATION_OF_MODEL)) {
			preferences.put(option.name(), Arrays.asList(option));
		}
		preferences.put("SHORT+PUNISH_DELETION",
				Arrays.asList(PreferenceOption.SHORT_SEQUENCES_OF_ACTIONS, PreferenceOption.PUNISH_DELETION));
		preferences.put("LONG+PUNISH_DELETION",
				Arrays.asList(PreferenceOption.LONG_SEQUENCES_OF_ACTIONS, PreferenceOption.PUNISH_DELETION));

		try (IsolatedKnowledge knowledge = new IsolatedKnowledge(); PrintWriter csv = new PrintWriter(output)) {
			csv.println("model;preferences;run;sequence;weight;solutions;bestFoundInEpisode;check");
			for (String folder : folders) {
				File[] files = new File(folder)
						.listFiles((dir, name) -> name.endsWith(".bpmn") && !name.startsWith("repaired-"));
				Arrays.sort(files);
				for (File file : files) {
					for (String name : preferences.keySet()) {
						for (int run = 1; run <= runs; run++) {
							knowledge.clear();
							// Remembered between runs otherwise.
							ModelType.BPMN2.getUnsupportedErrorCodes().clear();
							csv.println(file.getName() + ";" + name + ";" + run + ";"
									+ repair(file, preferences.get(name)));
						}
					}
					csv.flush();
					System.out.println(file.getName() + " done");
				}
			}
			System.out.println("Results written to " + output);
		}
	}

	private static String repair(File original, List<PreferenceOption> preferences) throws Exception {
		// The algorithm creates files next to the folder of the model.
		Path root = Files.createTempDirectory("g3");
		Path models = Files.createDirectories(root.resolve("models"));
		File file = Files.copy(original.toPath(), models.resolve(original.getName())).toFile();
		BpmnQModelFixer fixer = new BpmnQModelFixer(preferences);
		try {
			QSolution best = (QSolution) fixer.fixModel(file);
			String sequence = best.getSequence().stream()
					.map(applied -> applied.getAction().getName() + "@" + applied.getAction().getContextId())
					.collect(Collectors.joining(","));
			String check = BpmnRepairCheck.describe(BpmnTestModels.load(original),
					BpmnTestModels.load(best.getModel()));
			return sequence + ";" + best.getWeight() + ";" + fixer.getPossibleSolutions().size() + ";" + best.getId()
					+ ";" + check;
		} catch (NoErrorsInModelException e) {
			return "no errors;;;;";
		}
	}
}

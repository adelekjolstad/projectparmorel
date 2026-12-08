package no.hvl.projectparmorel.qlearning;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import no.hvl.projectparmorel.qlearning.ecore.EcoreAction;
import no.hvl.projectparmorel.qlearning.ecore.EcoreQModelFixer;
import no.hvl.projectparmorel.qlearning.knowledge.Knowledge;
import no.hvl.projectparmorel.qlearning.reward.PreferenceOption;

/**
 * Checks that the preference weights stored in knowledge.xml influence the
 * weights in the Q-table when they are loaded.
 * 
 * Knowledge always uses knowledge.xml in the working directory, so each scenario
 * runs in a separate JVM with a temporary working directory. The knowledge.xml of
 * the user is therefore never touched.
 */
class LoadedKnowledgeTest {
	private static final int ERROR = 40;
	private static final int CONTEXT = 0;
	private static final int ACTION = 1;
	private static final List<PreferenceOption> SHORT = Arrays.asList(PreferenceOption.SHORT_SEQUENCES_OF_ACTIONS);
	private static final List<PreferenceOption> PUNISH = Arrays.asList(PreferenceOption.PUNISH_DELETION);
	private static final List<PreferenceOption> BOTH = Arrays.asList(PreferenceOption.SHORT_SEQUENCES_OF_ACTIONS,
			PreferenceOption.PUNISH_DELETION);

	@TempDir
	Path workingDirectory;

	@Test
	public void constructorUsesTwentyPercentOfTheSelectedPreferences() throws Exception {
		assertEquals(800.0, run("constructor"));
	}

	@Test
	public void preferencesThatAreNotSelectedHaveNoInfluence() throws Exception {
		assertEquals(1000.0, run("constructorOnePreference"));
	}

	@Test
	public void noPreferencesGivesNoInfluence() throws Exception {
		assertEquals(0.0, run("noPreferences"));
	}

	@Test
	public void setPreferencesUsesTwentyPercentOfTheSelectedPreferences() throws Exception {
		assertEquals(800.0, run("setPreferences"));
	}

	@Test
	public void settingPreferencesTwiceDoesNotInfluenceTwice() throws Exception {
		assertEquals(800.0, run("setPreferencesTwice"));
	}

	@Test
	public void changingPreferencesReplacesTheInfluence() throws Exception {
		assertEquals(-200.0, run("changePreferences"));
	}

	@Test
	public void storedValuesSurviveLoadingAndSaving() throws Exception {
		assertEquals(800.0, run("saveAgain"));
	}

	private double run(String scenario) throws Exception {
		String classPath = Arrays.stream(System.getProperty("java.class.path").split(File.pathSeparator))
				.map(entry -> new File(entry).getAbsolutePath()).collect(Collectors.joining(File.pathSeparator));
		String java = System.getProperty("java.home") + File.separator + "bin" + File.separator + "java";
		File output = workingDirectory.resolve("output.txt").toFile();
		Process process = new ProcessBuilder(java, "-cp", classPath, Scenario.class.getName(), scenario)
				.directory(workingDirectory.toFile()).redirectErrorStream(true).redirectOutput(output).start();
		int exitCode = process.waitFor();
		List<String> lines = Files.readAllLines(output.toPath());
		assertEquals(0, exitCode, String.join("\n", lines));
		for (String line : lines) {
			if (line.startsWith("WEIGHT=")) {
				return Double.parseDouble(line.substring("WEIGHT=".length()));
			}
		}
		throw new IllegalStateException("No weight in output: " + String.join("\n", lines));
	}

	/**
	 * Run in a separate JVM. Stores 5000 for short sequences and -1000 for
	 * punishing deletion, then prints the weight after loading.
	 */
	static class Scenario {
		public static void main(String[] args) {
			storeKnowledge();
			QModelFixer fixer;
			switch (args[0]) {
			case "constructor":
				fixer = new EcoreQModelFixer(BOTH);
				break;
			case "constructorOnePreference":
				fixer = new EcoreQModelFixer(SHORT);
				break;
			case "noPreferences":
				fixer = new EcoreQModelFixer(Collections.emptyList());
				break;
			case "setPreferences":
				fixer = new EcoreQModelFixer();
				fixer.setPreferences(BOTH);
				break;
			case "setPreferencesTwice":
				fixer = new EcoreQModelFixer();
				fixer.setPreferences(BOTH);
				fixer.setPreferences(new ArrayList<>(BOTH));
				break;
			case "changePreferences":
				fixer = new EcoreQModelFixer(SHORT);
				fixer.setPreferences(PUNISH);
				break;
			case "saveAgain":
				new EcoreQModelFixer(BOTH).knowledge.save();
				fixer = new EcoreQModelFixer(BOTH);
				break;
			default:
				throw new IllegalArgumentException(args[0]);
			}
			System.out.println("WEIGHT=" + fixer.knowledge.getQTable().getWeight(ERROR, CONTEXT, ACTION));
		}

		private static void storeKnowledge() {
			Knowledge knowledge = new Knowledge();
			Action action = new EcoreAction(ACTION, "action", null, CONTEXT);
			knowledge.getQTable().setAction(ERROR, CONTEXT, action);
			knowledge.getQTable().setTagValueInTagDictionary(ERROR, CONTEXT, ACTION,
					PreferenceOption.SHORT_SEQUENCES_OF_ACTIONS.id, 5000);
			knowledge.getQTable().setTagValueInTagDictionary(ERROR, CONTEXT, ACTION,
					PreferenceOption.PUNISH_DELETION.id, -1000);
			action.savePreferenceWeights();
			knowledge.save();
		}
	}
}

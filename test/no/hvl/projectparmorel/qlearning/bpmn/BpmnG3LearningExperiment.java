package no.hvl.projectparmorel.qlearning.bpmn;

import java.io.File;
import java.io.PrintWriter;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.LogManager;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import no.hvl.projectparmorel.qlearning.ModelType;
import no.hvl.projectparmorel.qlearning.QModelFixer;
import no.hvl.projectparmorel.qlearning.QSolution;
import no.hvl.projectparmorel.qlearning.reward.PreferenceOption;

/**
 * Checks if the algorithm learns something, by looking at every episode instead of
 * only the winner. Each model is repaired many times in three settings:
 * <ul>
 * <li>learning: as normal, without knowledge from before</li>
 * <li>random: only random choices, as a baseline</li>
 * <li>second-run: as normal, with the knowledge from one run before, where the best
 * solution was rewarded</li>
 * </ul>
 * The best reward is the highest one any episode got for the model and the
 * preference. Run with the root of ParmorelRunnable as the working directory. The
 * results are written to fixed/g3-testing.
 */
public class BpmnG3LearningExperiment {
	private static final int RUNS = 100;
	private static final String[] MODELS = { "g3_two_ends", "g3_three_ends", "g3_three_starts",
			"g3_multiple_violations" };
	private static final PreferenceOption[] PREFERENCES = { PreferenceOption.PUNISH_DELETION,
			PreferenceOption.PUNISH_MODIFICATION_OF_MODEL, PreferenceOption.REWARD_MODIFICATION_OF_MODEL,
			PreferenceOption.REPAIR_HIGH_IN_CONTEXT_HIERARCHY };
	private static final String[] SETTINGS = { "learning", "random", "second-run" };

	public static void main(String[] args) throws Exception {
		LogManager.getLogManager().reset();
		EpisodeRecorder recorder = new EpisodeRecorder();
		Logger logger = Logger.getLogger(QModelFixer.LOGGER_NAME);
		logger.setUseParentHandlers(false);
		logger.addHandler(recorder);

		File folder = new File("fixed/g3-testing");
		folder.mkdirs();
		try (IsolatedKnowledge knowledge = new IsolatedKnowledge();
				PrintWriter episodes = new PrintWriter(new File(folder, "learning-episodes.csv"));
				PrintWriter summary = new PrintWriter(new File(folder, "learning-summary.txt"))) {
			episodes.println("model;preference;setting;run;episode;reward;actions");
			print(summary, "Share of runs (%) where the episode got the best reward. " + RUNS + " runs per line.");
			print(summary, "'found' is the average first episode with the best reward, 'never' the runs without it.");
			print(summary, "'remembered' is the runs that started with a learned weight other than 0.");
			print(summary, String.format("%n%-23s %-33s %-11s %5s %5s %6s %7s %6s %6s %11s", "model", "preference",
					"setting", "ep 0", "1-4", "5-11", "12-24", "found", "never", "remembered"));

			for (String model : MODELS) {
				for (PreferenceOption preference : PREFERENCES) {
					List<List<Run>> results = new ArrayList<>();
					double best = -Double.MAX_VALUE;
					for (String setting : SETTINGS) {
						List<Run> runs = new ArrayList<>();
						for (int number = 1; number <= RUNS; number++) {
							knowledge.clear();
							if (setting.equals("second-run")) {
								repair(model, preference, false, true, recorder);
							}
							Run run = repair(model, preference, setting.equals("random"), false, recorder);
							runs.add(run);
							for (int i = 0; i < run.rewards.size(); i++) {
								best = Math.max(best, run.rewards.get(i));
								episodes.println(model + ";" + preference + ";" + setting + ";" + number + ";" + i + ";"
										+ run.rewards.get(i) + ";" + run.actions.get(i));
							}
						}
						results.add(runs);
					}
					for (int i = 0; i < SETTINGS.length; i++) {
						print(summary, summarize(model, preference, SETTINGS[i], results.get(i), best));
					}
					summary.flush();
				}
			}
		}
		System.out.println("\nResults written to " + folder.getAbsolutePath());
	}

	private static void print(PrintWriter file, String line) {
		System.out.println(line);
		file.println(line);
	}

	/**
	 * Repairs the model once. With rewardBest, the best solution is rewarded and the
	 * knowledge saved, as the strategies do for the solution they choose. Only then are
	 * the preference values stored, so that the next run can remember them.
	 */
	private static Run repair(String model, PreferenceOption preference, boolean onlyRandom, boolean rewardBest,
			EpisodeRecorder recorder) throws Exception {
		// Remembered between runs otherwise.
		ModelType.BPMN2.getUnsupportedErrorCodes().clear();
		// The algorithm creates files next to the folder of the model.
		Path models = Files.createDirectories(Files.createTempDirectory("g3").resolve("models"));
		File file = Files.copy(new File(BpmnTestModels.FOLDER, model + ".bpmn").toPath(),
				models.resolve(model + ".bpmn")).toFile();

		BpmnQModelFixer fixer = new BpmnQModelFixer(Arrays.asList(preference));
		if (onlyRandom) {
			// Set here to not change the algorithm for the experiment.
			Field randomFactor = QModelFixer.class.getDeclaredField("randomFactor");
			randomFactor.setAccessible(true);
			randomFactor.setDouble(fixer, 1.0);
		}
		recorder.run = new Run();
		QSolution best = (QSolution) fixer.fixModel(file);
		if (rewardBest) {
			best.reward(true);
		}
		return recorder.run;
	}

	private static String summarize(String model, PreferenceOption preference, String setting, List<Run> runs,
			double best) {
		int found = 0;
		int sumOfFirstEpisodes = 0;
		int remembered = 0;
		for (Run run : runs) {
			for (int i = 0; i < run.rewards.size(); i++) {
				if (run.rewards.get(i) == best) {
					found++;
					sumOfFirstEpisodes += i;
					break;
				}
			}
			if (run.startedWithKnowledge) {
				remembered++;
			}
		}
		return String.format("%-23s %-33s %-11s %5s %5s %6s %7s %6s %6d %11d", model, preference, setting,
				share(runs, best, 0, 0), share(runs, best, 1, 4), share(runs, best, 5, 11), share(runs, best, 12, 24),
				found == 0 ? "-" : String.format("%.1f", (double) sumOfFirstEpisodes / found), runs.size() - found,
				remembered);
	}

	private static String share(List<Run> runs, double best, int from, int to) {
		int episodes = 0;
		int withBest = 0;
		for (Run run : runs) {
			for (int i = from; i <= to && i < run.rewards.size(); i++) {
				episodes++;
				if (run.rewards.get(i) == best) {
					withBest++;
				}
			}
		}
		return episodes == 0 ? "-" : String.valueOf(Math.round(100.0 * withBest / episodes));
	}

	/**
	 * What happened in the episodes of one repair.
	 */
	private static class Run {
		private final List<Double> rewards = new ArrayList<>();
		private final List<String> actions = new ArrayList<>();
		private boolean startedWithKnowledge;
	}

	/**
	 * Reads the episodes from what the algorithm logs.
	 */
	private static class EpisodeRecorder extends Handler {
		private static final Pattern ACTION = Pattern.compile("Chose action (\\S+) in context (\\d+) with weight (\\S+)");
		private static final Pattern REWARD = Pattern.compile("EPISODE \\d+ TOTAL REWARD (\\S+)");

		private Run run;
		private List<String> chosen = new ArrayList<>();

		@Override
		public void publish(LogRecord record) {
			Matcher action = ACTION.matcher(record.getMessage());
			if (action.find()) {
				if (run.rewards.isEmpty() && chosen.isEmpty() && Double.parseDouble(action.group(3)) != 0) {
					run.startedWithKnowledge = true;
				}
				chosen.add(action.group(1) + "@" + action.group(2));
				return;
			}
			Matcher reward = REWARD.matcher(record.getMessage());
			if (reward.find()) {
				run.rewards.add(Double.parseDouble(reward.group(1)));
				run.actions.add(String.join(",", chosen));
				chosen.clear();
			}
		}

		@Override
		public void flush() {
		}

		@Override
		public void close() {
		}
	}
}

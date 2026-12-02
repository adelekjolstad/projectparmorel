package no.hvl.projectparmorel.qlearning.bpmn;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import no.hvl.projectparmorel.Solution;
import no.hvl.projectparmorel.exceptions.NoErrorsInModelException;
import no.hvl.projectparmorel.qlearning.QSolution;
import no.hvl.projectparmorel.qlearning.reward.PreferenceOption;

/**
 * Tests complete repairs with Q-learning. The algorithm is random, so the tests only
 * check what should hold for every run.
 */
class BpmnQModelFixerTest {
	private static final String[] MODELS_WITH_ERRORS = { "g3_no_start", "g3_two_starts", "g3_three_starts",
			"g3_no_end", "g3_two_ends", "g3_three_ends", "g3_multiple_violations" };

	@TempDir
	Path folder;
	private IsolatedKnowledge knowledge;

	@BeforeEach
	public void setUp() throws Exception {
		knowledge = new IsolatedKnowledge();
	}

	@AfterEach
	public void tearDown() throws Exception {
		knowledge.close();
	}

	@Test
	public void allModelsAreRepairedWithoutChangingTheOriginal() throws Exception {
		for (String name : MODELS_WITH_ERRORS) {
			knowledge.clear();
			File file = copy(name);
			byte[] before = Files.readAllBytes(file.toPath());
			assertRepaired(name, repair(file));
			assertArrayEquals(before, Files.readAllBytes(file.toPath()), name);
		}
	}

	@Test
	public void allSolutionsAreRepaired() throws Exception {
		BpmnQModelFixer fixer = new BpmnQModelFixer();
		fixer.fixModel(copy("g3_multiple_violations"));
		assertFalse(fixer.getPossibleSolutions().isEmpty());
		for (Solution solution : fixer.getPossibleSolutions()) {
			assertRepaired("solution " + solution.getId(), solution);
		}
	}

	@Test
	public void knowledgeFromOneModelCanBeUsedForTheNext() throws Exception {
		for (String name : MODELS_WITH_ERRORS) {
			assertRepaired(name, repair(copy(name)));
		}
	}

	@Test
	public void aModelWithoutErrorsIsNotRepaired() throws Exception {
		File file = copy("g3_valid");
		assertThrows(NoErrorsInModelException.class, () -> repair(file));
	}

	@Test
	public void deletionIsAvoidedWhenItIsPunished() throws Exception {
		for (String name : new String[] { "g3_three_starts", "g3_three_ends", "g3_multiple_violations" }) {
			knowledge.clear();
			QSolution best = repair(copy(name), PreferenceOption.PUNISH_DELETION);
			assertRepaired(name, best);
			assertTrue(best.getSequence().stream().noneMatch(applied -> applied.getAction().isDelete()), name);
		}
	}

	@Test
	public void aShortSequenceIsChosenWhenItIsPreferred() throws Exception {
		QSolution best = repair(copy("g3_three_starts"), PreferenceOption.SHORT_SEQUENCES_OF_ACTIONS,
				PreferenceOption.PUNISH_DELETION);
		assertRepaired("g3_three_starts", best);
		assertEquals(1, best.getSequence().size());
	}

	@Test
	public void preferencesThatOnlyExistForEcoreDoNotPreventRepair() throws Exception {
		assertRepaired("g3_two_ends", repair(copy("g3_two_ends"),
				PreferenceOption.PREFER_CLOSE_DISTANCE_TO_ORIGINAL, PreferenceOption.PREFER_MAINTAINABILITY));
	}

	@Test
	public void allPreferencesInTheGuiCanBeUsed() throws Exception {
		for (int id = 0; id <= 6; id++) {
			PreferenceOption preference = PreferenceOption.valueOfID(id);
			knowledge.clear();
			File file = copy("g3_multiple_violations");
			assertRepaired(preference.toString(), repair(file, preference));
			Files.delete(file.toPath());
		}
	}

	private QSolution repair(File file, PreferenceOption... preferences) throws Exception {
		return (QSolution) new BpmnQModelFixer(Arrays.asList(preferences)).fixModel(file);
	}

	/**
	 * Copies the model to a sub-folder, because the algorithm creates files next to
	 * the folder of the model.
	 */
	private File copy(String name) throws Exception {
		Path models = Files.createDirectories(folder.resolve("models"));
		Path file = models.resolve(name + ".bpmn");
		Files.copy(new File(BpmnTestModels.FOLDER, name + ".bpmn").toPath(), file);
		return file.toFile();
	}

	private void assertRepaired(String name, Solution solution) {
		BpmnModel model = BpmnTestModels.load(solution.getModel());
		assertTrue(new BpmnErrorExtractor().extractErrorsFrom(model.getRepresentation(), true).isEmpty(), name);
	}
}

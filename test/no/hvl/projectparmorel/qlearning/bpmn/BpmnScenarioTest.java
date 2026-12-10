package no.hvl.projectparmorel.qlearning.bpmn;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.eclipse.bpmn2.Association;
import org.eclipse.bpmn2.FlowNode;
import org.eclipse.emf.ecore.resource.Resource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import no.hvl.projectparmorel.Solution;
import no.hvl.projectparmorel.qlearning.Action;
import no.hvl.projectparmorel.qlearning.AppliedAction;
import no.hvl.projectparmorel.qlearning.Error;
import no.hvl.projectparmorel.qlearning.knowledge.Knowledge;
import no.hvl.projectparmorel.qlearning.QSolution;
import no.hvl.projectparmorel.qlearning.reward.PreferenceOption;

/**
 * Tests which repair is chosen in the scenarios, and that it does not damage the
 * model. The knowledge file is set aside for each repair.
 */
class BpmnScenarioTest {
	@TempDir
	Path folder;

	@Test
	public void endEventsOfAlternativePathsAreMerged() throws Exception {
		assertChosen("s01_xor_split_two_ends", "mergeEndEvents");
	}

	@Test
	public void endEventsOfParallelPathsAreMerged() throws Exception {
		assertChosen("s02_and_split_two_ends", "mergeEndEvents");
	}

	@Test
	public void noScenarioIsDamagedWhenARepairWithoutDamageExists() throws Exception {
		for (String scenario : new String[] { "s01_xor_split_two_ends", "s02_and_split_two_ends",
				"s06_boundary_event", "s08_compensation", "s09_pools_message_flow", "s10_no_end_two_branches",
				"s11_without_incoming_outgoing", "s12_add_events_with_boundary",
				"s13_add_events_with_event_subprocess", "s14_compensation_boundary_two_ends" }) {
			BpmnQuality before = quality(new File(BpmnTestModels.FOLDER, "scenarios/" + scenario + ".bpmn"));
			Solution solution = repair(scenario);
			BpmnQuality after = quality(solution.getModel());
			assertEquals(0, after.newSeriousDefectsSince(before), scenario);
			assertEquals(0, after.newMinorDefectsSince(before), scenario);
		}
	}

	@Test
	public void deletionIsNotChosenEvenIfThePreferencesFavourIt() throws Exception {
		Solution solution = repair("s01_xor_split_two_ends", PreferenceOption.REPAIR_HIGH_IN_CONTEXT_HIERARCHY);
		assertEquals("mergeEndEvents", actions(solution).get(0));
	}

	@Test
	public void compensationIsLeftAloneWhenEndEventsAreMerged() throws Exception {
		Resource model = (Resource) BpmnTestModels.load(repair("s14_compensation_boundary_two_ends").getModel())
				.getRepresentation();
		Association association = (Association) model.getEObject("Association_1");
		assertSame(model.getEObject("Boundary_1"), association.getSourceRef());
		assertSame(model.getEObject("Task_2"), association.getTargetRef());
		assertTrue(((FlowNode) model.getEObject("Task_2")).getIncoming().isEmpty());
		assertNull(model.getEObject("End_2"));
	}

	/**
	 * A known limitation: the rule is only checked at the level of the process.
	 */
	@Test
	public void endEventsInSubProcessesAreNotDetected() {
		assertTrue(new BpmnErrorExtractor()
				.extractErrorsFrom(BpmnTestModels.load("scenarios/s07_subprocess").getRepresentation(), true)
				.isEmpty());
	}

	@Test
	public void aMissingGatewayIsMinorButAnUnconnectedPathIsSerious() {
		assertDefects("g3_two_ends", 0, 1, "removeExtraEndEvents", 0);
		assertDefects("g3_two_ends", 1, 1, "delete", 1);
		assertDefects("g3_two_ends", 0, 0, "mergeEndEvents", 0);
	}

	@Test
	public void deletingAnEventLosesItsNameButRemovingOrMergingKeepsIt() {
		assertDefects("g3_two_starts", 0, 1, "delete", 2);
		assertDefects("g3_two_starts", 0, 0, "removeExtraStartEvents", 0);
		assertDefects("g3_two_starts", 0, 0, "mergeStartEvents", 0);
	}

	private void assertDefects(String modelName, int serious, int minor, String actionName, int contextId) {
		BpmnModel model = BpmnTestModels.load(modelName);
		Resource resource = (Resource) model.getRepresentation();
		BpmnQuality before = BpmnQuality.of(resource);
		Knowledge knowledge = new Knowledge();
		List<Error> errors = new BpmnErrorExtractor().extractErrorsFrom(resource, true);
		Action found = new BpmnActionExtractor().extractActionsNotInQTableFor(knowledge.getQTable(), errors).stream()
				.filter(action -> action.getName().equals(actionName)).findFirst().get();
		new BpmnModelProcessor(knowledge).tryApplyAction(errors.get(0),
				new BpmnAction(found.getId(), found.getName(), found.getMethod(), contextId), model);
		BpmnQuality after = BpmnQuality.of(resource);
		assertEquals(serious, after.newSeriousDefectsSince(before), actionName);
		assertEquals(minor, after.newMinorDefectsSince(before), actionName);
	}

	private void assertChosen(String scenario, String action) throws Exception {
		assertEquals(action, actions(repair(scenario)).get(0));
	}

	private List<String> actions(Solution solution) {
		List<String> names = new ArrayList<>();
		for (AppliedAction applied : ((QSolution) solution).getSequence()) {
			names.add(applied.getAction().getName());
		}
		return names;
	}

	private Solution repair(String scenario, PreferenceOption... preferences) throws Exception {
		Path subFolder = Files.createTempDirectory(folder, "repair");
		File model = subFolder.resolve(scenario + ".bpmn").toFile();
		Files.copy(new File(BpmnTestModels.FOLDER, "scenarios/" + scenario + ".bpmn").toPath(), model.toPath());
		try (IsolatedKnowledge knowledge = new IsolatedKnowledge()) {
			return new BpmnQModelFixer(Arrays.asList(preferences)).fixModel(model);
		}
	}

	private BpmnQuality quality(File file) {
		return BpmnQuality.of((Resource) BpmnTestModels.load(file).getRepresentation());
	}
}

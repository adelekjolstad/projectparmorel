package no.hvl.projectparmorel.qlearning.bpmn;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import javax.xml.parsers.DocumentBuilderFactory;

import org.eclipse.bpmn2.ExclusiveGateway;
import org.eclipse.bpmn2.FlowElement;
import org.eclipse.bpmn2.MessageFlow;
import org.eclipse.bpmn2.ParallelGateway;
import org.eclipse.bpmn2.SequenceFlow;
import org.eclipse.bpmn2.di.BPMNEdge;
import org.eclipse.bpmn2.di.BPMNShape;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.resource.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

import no.hvl.projectparmorel.qlearning.Action;
import no.hvl.projectparmorel.qlearning.Error;
import no.hvl.projectparmorel.qlearning.knowledge.Knowledge;

/**
 * Tests which actions are found to repair each error, and what they do to the models.
 */
class BpmnModelProcessorTest {
	@TempDir
	Path folder;
	private Knowledge knowledge;
	private BpmnModelProcessor processor;

	@BeforeEach
	public void setUp() {
		knowledge = new Knowledge();
		processor = new BpmnModelProcessor(knowledge);
	}

	@Test
	public void theRepairsFoundForAMissingStartEvent() throws Exception {
		assertRepairs("g3_no_start", "addStartEvent 0");
	}

	@Test
	public void theRepairsFoundForSeveralStartEvents() throws Exception {
		assertRepairs("g3_two_starts", "removeExtraStartEvents 0", "mergeStartEvents 0", "delete 1", "delete 2");
	}

	@Test
	public void theRepairsFoundForAMissingEndEvent() throws Exception {
		assertRepairs("g3_no_end", "addEndEvent 0");
	}

	@Test
	public void theRepairsFoundForSeveralEndEvents() throws Exception {
		assertRepairs("g3_two_ends", "removeExtraEndEvents 0", "mergeEndEvents 0", "delete 1", "delete 2");
	}

	@Test
	public void actionsThatRemoveOneOfSeveralSurplusStartEventsAreFound() {
		assertFound("g3_three_starts", "removeExtraStartEvents 0", "mergeStartEvents 0", "delete 1", "delete 2",
				"delete 3");
	}

	@Test
	public void actionsThatRemoveOneOfSeveralSurplusEndEventsAreFound() {
		assertFound("g3_three_ends", "removeExtraEndEvents 0", "mergeEndEvents 0", "delete 1", "delete 2", "delete 3");
	}

	@Test
	public void threeStartEventsCanBeRepairedOneAtATime() {
		assertErrorsLeftAfterEachDeletion("g3_three_starts", 1, 0);
	}

	@Test
	public void threeEndEventsCanBeRepairedOneAtATime() {
		assertErrorsLeftAfterEachDeletion("g3_three_ends", 1, 0);
	}

	@Test
	public void differentErrorsCanBeRepairedByOneActionEach() {
		assertErrorsLeftAfterEachDeletion("g3_multiple_violations", 1, 0);
	}

	@Test
	public void threeStartEventsCanBeRepairedByASingleAction() {
		assertErrorsLeftAfter("removeExtraStartEvents", "g3_three_starts", 0);
		assertErrorsLeftAfter("mergeStartEvents", "g3_three_starts", 0);
	}

	@Test
	public void threeEndEventsCanBeRepairedByASingleAction() {
		assertErrorsLeftAfter("removeExtraEndEvents", "g3_three_ends", 0);
		assertErrorsLeftAfter("mergeEndEvents", "g3_three_ends", 0);
	}

	@Test
	public void initializingTheQTableDoesNotChangeTheModel() {
		BpmnModel model = BpmnTestModels.load("g3_multiple_violations");
		processor.initializeQTableForErrorsInModel(model);
		assertEquals(2, extractErrors(model).size());
	}

	@Test
	public void anActionLearnedForMoreEventsThanTheModelHasIsAppliedToTheLastEvent() {
		BpmnModel model = BpmnTestModels.load("g3_two_starts");
		Error error = extractErrors(model).get(0);
		Action action = new BpmnAction(BpmnAction.DELETE_ID, "delete", null, 3);
		assertEquals(0, processor.tryApplyAction(error, action, model).size());
		assertTrue(((Resource) model.getRepresentation()).getEObject("Start_1") != null);
		assertNull(((Resource) model.getRepresentation()).getEObject("Start_2"));
	}

	@Test
	public void theProcessCanNotBeDeleted() {
		BpmnModel model = BpmnTestModels.load("g3_two_starts");
		Error error = extractErrors(model).get(0);
		Action action = new BpmnAction(BpmnAction.DELETE_ID, "delete", null, 0);
		assertEquals(1, processor.tryApplyAction(error, action, model).size());
	}

	@Test
	public void aHandWrittenActionCanBeSavedAndLoaded() throws Exception {
		BpmnModel model = BpmnTestModels.load("g3_no_start");
		Action action = find("addStartEvent", extractErrors(model));
		Document document = DocumentBuilderFactory.newInstance().newDocumentBuilder().newDocument();
		Element element = document.createElement("action");
		action.saveTo(document, element);

		Action loaded = new BpmnAction(element);
		assertEquals(0, processor.tryApplyAction(extractErrors(model).get(0), loaded, model).size());
	}

	@Test
	public void addedEventsAreNamed() {
		assertEquals("Process started", nameAfter("addStartEvent", "g3_no_start", "StartEvent_new1"));
		assertEquals("Process ended", nameAfter("addEndEvent", "g3_no_end", "EndEvent_new1"));
	}

	@Test
	public void theEventKeptAfterRemovingOrMergingIsNamedAfterAllOfThem() {
		String name = "Order shipped or Order rejected";
		assertEquals(name, nameAfter("removeExtraEndEvents", "scenarios/s01_xor_split_two_ends", "End_1"));
		assertEquals(name, nameAfter("mergeEndEvents", "scenarios/s01_xor_split_two_ends", "End_1"));
	}

	@Test
	public void mergedEndEventsAreJoinedTheWayThePathsWereSplit() {
		assertTrue(modelAfter("mergeEndEvents", "scenarios/s01_xor_split_two_ends")
				.getEObject("Gateway_new1") instanceof ExclusiveGateway);
		assertTrue(modelAfter("mergeEndEvents", "scenarios/s02_and_split_two_ends")
				.getEObject("Gateway_new1") instanceof ParallelGateway);
	}

	@Test
	public void noGatewayIsAddedWhenTheStartEventsLeadToTheSameNode() {
		assertNull(modelAfter("mergeStartEvents", "g3_two_starts").getEObject("Gateway_new1"));
	}

	@Test
	public void messageFlowsAreMovedToTheKeptEvent() {
		for (String action : Arrays.asList("removeExtraEndEvents", "mergeEndEvents")) {
			Resource model = modelAfter(action, "scenarios/s09_pools_message_flow");
			for (Iterator<EObject> contents = model.getAllContents(); contents.hasNext();) {
				EObject object = contents.next();
				if (object instanceof MessageFlow) {
					assertNotNull(((MessageFlow) object).getSourceRef(), action);
					assertNotNull(((MessageFlow) object).getTargetRef(), action);
				}
			}
		}
	}

	private Resource modelAfter(String actionName, String modelName) {
		BpmnModel model = BpmnTestModels.load(modelName);
		List<Error> errors = extractErrors(model);
		processor.tryApplyAction(errors.get(0), find(actionName, errors), model);
		return (Resource) model.getRepresentation();
	}

	private String nameAfter(String actionName, String modelName, String eventId) {
		BpmnModel model = BpmnTestModels.load(modelName);
		List<Error> errors = extractErrors(model);
		processor.tryApplyAction(errors.get(0), find(actionName, errors), model);
		return ((FlowElement) ((Resource) model.getRepresentation()).getEObject(eventId)).getName();
	}

	/**
	 * Checks that exactly the expected actions, written as name and context, are
	 * found, and that each of them leaves a correct model when saved.
	 */
	private void assertRepairs(String modelName, String... expected) throws Exception {
		for (Action action : assertFound(modelName, expected)) {
			assertLeavesCorrectModel(modelName, extractErrors(BpmnTestModels.load(modelName)).get(0), action);
		}
	}

	/**
	 * Checks that exactly the expected actions, written as name and context, are found.
	 * 
	 * @return the actions
	 */
	private List<Action> assertFound(String modelName, String... expected) {
		BpmnModel model = BpmnTestModels.load(modelName);
		Error error = extractErrors(model).get(0);
		List<Action> pool = new BpmnActionExtractor().extractActionsNotInQTableFor(knowledge.getQTable(),
				Arrays.asList(error));
		assertTrue(processor.initializeQTableForErrorsInModel(model).isEmpty());

		Set<String> found = new TreeSet<>();
		List<Action> actions = new ArrayList<>();
		for (int contextId = 0; contextId < error.getContexts().size(); contextId++) {
			for (Action action : pool) {
				if (knowledge.getQTable().containsActionForErrorAndContext(error.getCode(), contextId,
						action.getId())) {
					found.add(action.getName() + " " + contextId);
					actions.add(new BpmnAction(action.getId(), action.getName(), action.getMethod(), contextId));
				}
			}
		}
		assertEquals(new TreeSet<>(Arrays.asList(expected)), found);
		return actions;
	}

	private void assertErrorsLeftAfterEachDeletion(String modelName, int... expected) {
		BpmnModel model = BpmnTestModels.load(modelName);
		Action delete = new BpmnAction(BpmnAction.DELETE_ID, "delete", null, 1);
		for (int errorsLeft : expected) {
			assertEquals(errorsLeft, processor.tryApplyAction(extractErrors(model).get(0), delete, model).size());
		}
	}

	private void assertErrorsLeftAfter(String actionName, String modelName, int expected) {
		BpmnModel model = BpmnTestModels.load(modelName);
		List<Error> errors = extractErrors(model);
		assertEquals(expected, processor.tryApplyAction(errors.get(0), find(actionName, errors), model).size());
	}

	private void assertLeavesCorrectModel(String modelName, Error error, Action action) throws Exception {
		String name = modelName + action.getName() + action.getContextId();
		File file = folder.resolve(name + ".bpmn").toFile();
		Files.copy(new File(BpmnTestModels.FOLDER, modelName + ".bpmn").toPath(), file.toPath());
		BpmnModel model = BpmnTestModels.load(file);
		processor.tryApplyAction(error, action, model);
		model.save();

		BpmnModel saved = BpmnTestModels.load(file);
		assertEquals(0, extractErrors(saved).size(), name);

		Set<Object> elements = new HashSet<>();
		Set<Object> shown = new HashSet<>();
		for (Iterator<EObject> contents = ((Resource) saved.getRepresentation()).getAllContents(); contents
				.hasNext();) {
			EObject object = contents.next();
			if (object instanceof FlowElement) {
				elements.add(object);
			} else if (object instanceof BPMNShape) {
				shown.add(((BPMNShape) object).getBpmnElement());
			} else if (object instanceof BPMNEdge) {
				shown.add(((BPMNEdge) object).getBpmnElement());
			}
			if (object instanceof SequenceFlow) {
				assertTrue(elementsContain(saved, ((SequenceFlow) object).getSourceRef()), name);
				assertTrue(elementsContain(saved, ((SequenceFlow) object).getTargetRef()), name);
			}
		}
		assertEquals(elements, shown, name + ": the diagram should show exactly the elements of the process");
	}

	private boolean elementsContain(BpmnModel model, EObject element) {
		return element != null && element.eResource() == model.getRepresentation();
	}

	private Action find(String name, List<Error> errors) {
		return new BpmnActionExtractor().extractActionsNotInQTableFor(knowledge.getQTable(), errors).stream()
				.filter(action -> action.getName().equals(name)).findFirst().get();
	}

	private List<Error> extractErrors(BpmnModel model) {
		return new BpmnErrorExtractor().extractErrorsFrom(model.getRepresentation(), true);
	}
}

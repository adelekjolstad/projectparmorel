package no.hvl.projectparmorel.qlearning.bpmn;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.eclipse.bpmn2.StartEvent;
import org.junit.jupiter.api.Test;

import no.hvl.projectparmorel.qlearning.Error;

class BpmnErrorExtractorTest {

	@Test
	public void aModelWithOneStartAndOneEndEventHasNoErrors() {
		assertErrors("g3_valid");
	}

	@Test
	public void aMissingStartEventIsDetected() {
		assertErrors("g3_no_start", BpmnErrorExtractor.NO_START_EVENT);
	}

	@Test
	public void severalStartEventsAreDetected() {
		assertErrors("g3_two_starts", BpmnErrorExtractor.MULTIPLE_START_EVENTS);
	}

	@Test
	public void aMissingEndEventIsDetected() {
		assertErrors("g3_no_end", BpmnErrorExtractor.NO_END_EVENT);
	}

	@Test
	public void severalEndEventsAreDetected() {
		assertErrors("g3_two_ends", BpmnErrorExtractor.MULTIPLE_END_EVENTS);
	}

	@Test
	public void severalViolationsInTheSameModelAreAllDetected() {
		assertErrors("g3_multiple_violations", BpmnErrorExtractor.MULTIPLE_START_EVENTS,
				BpmnErrorExtractor.MULTIPLE_END_EVENTS);
	}

	@Test
	public void everySurplusStartEventIsAnError() {
		assertErrors("g3_three_starts", BpmnErrorExtractor.MULTIPLE_START_EVENTS,
				BpmnErrorExtractor.MULTIPLE_START_EVENTS);
	}

	@Test
	public void everySurplusEndEventIsAnError() {
		assertErrors("g3_three_ends", BpmnErrorExtractor.MULTIPLE_END_EVENTS, BpmnErrorExtractor.MULTIPLE_END_EVENTS);
	}

	@Test
	public void theContextsAreTheProcessFollowedByTheEvents() {
		List<?> contexts = extract("g3_two_starts").get(0).getContexts();
		assertEquals(3, contexts.size());
		assertTrue(contexts.get(0) instanceof org.eclipse.bpmn2.Process);
		assertTrue(contexts.get(1) instanceof StartEvent);
		assertTrue(contexts.get(2) instanceof StartEvent);
	}

	@Test
	public void aModelThatIsNotAResourceIsRejected() {
		assertThrows(IllegalArgumentException.class,
				() -> new BpmnErrorExtractor().extractErrorsFrom("not a resource", true));
	}

	private void assertErrors(String modelName, Integer... expectedCodes) {
		List<Integer> codes = extract(modelName).stream().map(Error::getCode).collect(Collectors.toList());
		assertEquals(Arrays.asList(expectedCodes), codes);
	}

	private List<Error> extract(String modelName) {
		return new BpmnErrorExtractor().extractErrorsFrom(BpmnTestModels.load(modelName).getRepresentation(), true);
	}
}

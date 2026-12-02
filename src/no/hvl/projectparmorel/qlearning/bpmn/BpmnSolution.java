package no.hvl.projectparmorel.qlearning.bpmn;

import no.hvl.projectparmorel.exceptions.DistanceUnavailableException;
import no.hvl.projectparmorel.qlearning.QSolution;

/**
 * A solution for a BPMN model. The distance and quality metrics only exist for
 * Ecore models, so they are unavailable here.
 */
public class BpmnSolution extends QSolution {

	@Override
	public double calculateDistanceFromOriginal() throws DistanceUnavailableException {
		// The preference for close distance expects the exception to have a cause.
		String message = "The distance is not implemented for BPMN models.";
		throw new DistanceUnavailableException(message, new UnsupportedOperationException(message));
	}

	@Override
	public double calculateMaintainability() {
		return -1;
	}

	@Override
	public double calculateUnderstandability() {
		return -1;
	}

	@Override
	public double calculateComplexity() {
		return -1;
	}

	@Override
	public double calculateReuse() {
		return -1;
	}

	@Override
	public double calculateRelaxation() {
		return -1;
	}
}

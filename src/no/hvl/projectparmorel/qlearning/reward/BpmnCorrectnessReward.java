package no.hvl.projectparmorel.qlearning.reward;

import org.eclipse.emf.ecore.resource.Resource;

import no.hvl.projectparmorel.qlearning.Model;
import no.hvl.projectparmorel.qlearning.ModelType;
import no.hvl.projectparmorel.qlearning.bpmn.BpmnErrorExtractor;
import no.hvl.projectparmorel.qlearning.bpmn.BpmnQuality;

/**
 * Rewards actions on BPMN models for leaving a correct model, independent of the
 * preferences of the user. Does nothing for other models.
 */
class BpmnCorrectnessReward {
	private static final int PER_ERROR_REPAIRED = 500;
	private static final int PER_SERIOUS_DEFECT = 1000;
	private static final int PER_MINOR_DEFECT = 200;

	private BpmnQuality qualityBefore;
	private int errorsBefore;

	void initializeBeforeApplyingAction(Model model) {
		if (model.getModelType() == ModelType.BPMN2) {
			qualityBefore = BpmnQuality.of((Resource) model.getRepresentation());
			errorsBefore = countErrors(model);
		}
	}

	/**
	 * The reward is per error repaired, so that several small steps are not worth
	 * more than one step that repairs the same errors.
	 */
	int rewardFor(Model model) {
		if (model.getModelType() != ModelType.BPMN2 || qualityBefore == null) {
			return 0;
		}
		BpmnQuality after = BpmnQuality.of((Resource) model.getRepresentation());
		int penalty = PER_SERIOUS_DEFECT * after.newSeriousDefectsSince(qualityBefore)
				+ PER_MINOR_DEFECT * after.newMinorDefectsSince(qualityBefore);
		if (penalty > 0) {
			return -penalty;
		}
		return PER_ERROR_REPAIRED * Math.max(0, errorsBefore - countErrors(model));
	}

	private int countErrors(Model model) {
		return new BpmnErrorExtractor().extractErrorsFrom(model.getRepresentation(), false).size();
	}
}

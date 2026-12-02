package no.hvl.projectparmorel.qlearning.bpmn;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.eclipse.bpmn2.Definitions;
import org.eclipse.bpmn2.DocumentRoot;
import org.eclipse.bpmn2.EndEvent;
import org.eclipse.bpmn2.FlowElement;
import org.eclipse.bpmn2.RootElement;
import org.eclipse.bpmn2.StartEvent;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.resource.Resource;

import no.hvl.projectparmorel.qlearning.Error;
import no.hvl.projectparmorel.qlearning.ErrorExtractor;
import no.hvl.projectparmorel.qlearning.ModelType;

/**
 * Finds violations of 7PMG guideline G3: use exactly one start event and one end
 * event. The guideline is not part of the BPMN metamodel, so it is checked here
 * and not by the EMF Diagnostician.
 *
 * Only the direct elements of each process are considered; events inside
 * sub-processes are not counted.
 */
public class BpmnErrorExtractor implements ErrorExtractor {
	public static final int NO_START_EVENT = 9001;
	public static final int MULTIPLE_START_EVENTS = 9002;
	public static final int NO_END_EVENT = 9003;
	public static final int MULTIPLE_END_EVENTS = 9004;

	private Set<Integer> unsupportedErrorCodes;

	public BpmnErrorExtractor() {
		this.unsupportedErrorCodes = ModelType.BPMN2.getUnsupportedErrorCodes();
	}

	@Override
	public List<Error> extractErrorsFrom(Object model, boolean includeUnsupported) {
		if (!(model instanceof Resource)) {
			throw new IllegalArgumentException("The model has to be of type org.eclipse.emf.ecore.resource.Resource");
		}

		List<Error> errors = new ArrayList<>();
		for (EObject root : ((Resource) model).getContents()) {
			Definitions definitions = getDefinitions(root);
			if (definitions != null) {
				List<RootElement> rootElements = definitions.getRootElements();
				for (int i = 0; i < rootElements.size(); i++) {
					if (rootElements.get(i) instanceof org.eclipse.bpmn2.Process) {
						errors.addAll(extractErrorsFrom((org.eclipse.bpmn2.Process) rootElements.get(i), i));
					}
				}
			}
		}

		if (!includeUnsupported) {
			errors.removeIf(error -> unsupportedErrorCodes.contains(error.getCode()));
		}
		return errors;
	}

	private Definitions getDefinitions(EObject root) {
		if (root instanceof DocumentRoot) {
			return ((DocumentRoot) root).getDefinitions();
		}
		return root instanceof Definitions ? (Definitions) root : null;
	}

	/**
	 * Extracts the G3 errors from a process.
	 *
	 * @param process
	 * @param processIndex is the index of the process among the root elements of the
	 *                     definitions, stored as the package index of the error.
	 * @return the errors found in the process
	 */
	private List<Error> extractErrorsFrom(org.eclipse.bpmn2.Process process, int processIndex) {
		List<FlowElement> startEvents = new ArrayList<>();
		List<FlowElement> endEvents = new ArrayList<>();
		for (FlowElement element : process.getFlowElements()) {
			if (element instanceof StartEvent) {
				startEvents.add(element);
			} else if (element instanceof EndEvent) {
				endEvents.add(element);
			}
		}

		List<Error> errors = new ArrayList<>();
		addErrorsIfNotExactlyOne(errors, startEvents, "start", NO_START_EVENT, MULTIPLE_START_EVENTS, process,
				processIndex);
		addErrorsIfNotExactlyOne(errors, endEvents, "end", NO_END_EVENT, MULTIPLE_END_EVENTS, process, processIndex);
		return errors;
	}

	/**
	 * Adds one error if there are no events, and one for each event more than one, so
	 * the number of errors decreases for every surplus event that is removed. The
	 * contexts of the errors are the process followed by all the events, so the
	 * process has the same position regardless of the number of events.
	 */
	private void addErrorsIfNotExactlyOne(List<Error> errors, List<FlowElement> events, String kind, int noEventCode,
			int multipleEventsCode, org.eclipse.bpmn2.Process process, int processIndex) {
		List<Object> contexts = new ArrayList<>();
		contexts.add(process);
		contexts.addAll(events);
		String message = "The process '" + process.getId() + "' must have exactly one " + kind + " event, but has "
				+ events.size();
		if (events.isEmpty()) {
			errors.add(new Error(noEventCode, message, contexts, processIndex));
		}
		for (int surplus = 1; surplus < events.size(); surplus++) {
			errors.add(new Error(multipleEventsCode,
					message + " (surplus event " + surplus + " of " + (events.size() - 1) + ")", contexts,
					processIndex));
		}
	}
}

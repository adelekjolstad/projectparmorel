package no.hvl.projectparmorel.qlearning.bpmn;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import org.eclipse.bpmn2.Activity;
import org.eclipse.bpmn2.BoundaryEvent;
import org.eclipse.bpmn2.EndEvent;
import org.eclipse.bpmn2.Event;
import org.eclipse.bpmn2.ExclusiveGateway;
import org.eclipse.bpmn2.FlowNode;
import org.eclipse.bpmn2.MessageFlow;
import org.eclipse.bpmn2.SequenceFlow;
import org.eclipse.bpmn2.StartEvent;
import org.eclipse.bpmn2.SubProcess;
import org.eclipse.bpmn2.ThrowEvent;
import org.eclipse.bpmn2.CatchEvent;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.resource.Resource;

/**
 * Describes what a repair did to a model besides satisfying G3, which the error
 * extractor does not check.
 */
class BpmnRepairCheck {

	private BpmnRepairCheck() {
	}

	static String describe(BpmnModel before, BpmnModel after) {
		List<String> dangling = new ArrayList<>();
		for (FlowNode node : all(after, FlowNode.class)) {
			boolean outsideNormalFlow = node instanceof Activity && ((Activity) node).isIsForCompensation()
					|| node instanceof SubProcess && ((SubProcess) node).isTriggeredByEvent();
			boolean needsIncoming = !(node instanceof StartEvent) && !(node instanceof BoundaryEvent);
			if (!outsideNormalFlow && (needsIncoming && node.getIncoming().isEmpty()
					|| !(node instanceof EndEvent) && node.getOutgoing().isEmpty())) {
				dangling.add(node.getId());
			}
		}

		List<String> events = new ArrayList<>();
		for (Event event : all(after, Event.class)) {
			if (event instanceof StartEvent || event instanceof EndEvent) {
				events.add(event.getId() + "='" + (event.getName() == null ? "" : event.getName()) + "'");
			}
		}

		int unconditioned = 0;
		for (ExclusiveGateway gateway : all(after, ExclusiveGateway.class)) {
			if (gateway.getOutgoing().size() > 1) {
				for (SequenceFlow flow : gateway.getOutgoing()) {
					if (flow.getConditionExpression() == null && gateway.getId().contains("_new")) {
						unconditioned++;
					}
				}
			}
		}

		int brokenMessageFlows = 0;
		for (MessageFlow flow : all(after, MessageFlow.class)) {
			if (flow.getSourceRef() == null || flow.getTargetRef() == null) {
				brokenMessageFlows++;
			}
		}

		return "dangling=" + dangling + " eventTypesLost=" + (typedEvents(before) - typedEvents(after))
				+ " newXorFlowsWithoutCondition=" + unconditioned + " messageFlowsLost="
				+ (all(before, MessageFlow.class).size() - all(after, MessageFlow.class).size() + brokenMessageFlows)
				+ " events=" + events;
	}

	/**
	 * Counts the event definitions, such as message, timer, error and terminate.
	 */
	private static int typedEvents(BpmnModel model) {
		int count = 0;
		for (CatchEvent event : all(model, CatchEvent.class)) {
			count += event.getEventDefinitions().size();
		}
		for (ThrowEvent event : all(model, ThrowEvent.class)) {
			count += event.getEventDefinitions().size();
		}
		return count;
	}

	private static <T> List<T> all(BpmnModel model, Class<T> type) {
		List<T> elements = new ArrayList<>();
		for (Iterator<EObject> contents = ((Resource) model.getRepresentation()).getAllContents(); contents.hasNext();) {
			EObject content = contents.next();
			if (type.isInstance(content)) {
				elements.add(type.cast(content));
			}
		}
		return elements;
	}
}

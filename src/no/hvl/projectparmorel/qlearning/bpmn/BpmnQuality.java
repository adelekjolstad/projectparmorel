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
import org.eclipse.bpmn2.Gateway;
import org.eclipse.bpmn2.InclusiveGateway;
import org.eclipse.bpmn2.MessageFlow;
import org.eclipse.bpmn2.ParallelGateway;
import org.eclipse.bpmn2.SequenceFlow;
import org.eclipse.bpmn2.StartEvent;
import org.eclipse.bpmn2.SubProcess;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.resource.Resource;

/**
 * Judges what a repair does to a BPMN model besides removing errors. Two
 * measurements, before and after an action, show whether the action damaged the
 * model.
 */
public class BpmnQuality {
	private final int unconnectedNodes;
	private final int joinsAndSplitsWithoutGateway;
	private final int wrongJoins;
	private final int pointlessGateways;
	private final int messageFlows;
	private final int eventDefinitions;

	private BpmnQuality(Resource model) {
		int unconnected = 0;
		int implicit = 0;
		int wrong = 0;
		int pointless = 0;
		int messages = 0;
		int definitions = 0;
		for (Iterator<EObject> contents = model.getAllContents(); contents.hasNext();) {
			EObject content = contents.next();
			if (content instanceof MessageFlow && ((MessageFlow) content).getSourceRef() != null
					&& ((MessageFlow) content).getTargetRef() != null) {
				messages++;
			}
			if (content instanceof Event && BpmnRepairActions.hasDefinition((Event) content)) {
				definitions++;
			}
			if (!(content instanceof FlowNode)) {
				continue;
			}
			FlowNode node = (FlowNode) content;
			int in = node.getIncoming().size();
			int out = node.getOutgoing().size();
			if (isUnconnected(node)) {
				unconnected++;
			}
			if (node instanceof Gateway) {
				if (in == 1 && out == 1) {
					pointless++;
				}
				if (in > 1 && isWrongJoin((Gateway) node)) {
					wrong++;
				}
			} else {
				implicit += (in > 1 ? 1 : 0) + (out > 1 ? 1 : 0);
			}
		}
		unconnectedNodes = unconnected;
		joinsAndSplitsWithoutGateway = implicit;
		wrongJoins = wrong;
		pointlessGateways = pointless;
		messageFlows = messages;
		eventDefinitions = definitions;
	}

	public static BpmnQuality of(Resource model) {
		return new BpmnQuality(model);
	}

	/**
	 * Counts the defects in this measurement that were not there before. Each kind is
	 * counted on its own, so that repairing one kind does not hide another.
	 */
	public int newDefectsSince(BpmnQuality before) {
		return increase(before.unconnectedNodes, unconnectedNodes)
				+ increase(before.joinsAndSplitsWithoutGateway, joinsAndSplitsWithoutGateway)
				+ increase(before.wrongJoins, wrongJoins) + increase(before.pointlessGateways, pointlessGateways)
				+ increase(messageFlows, before.messageFlows) + increase(eventDefinitions, before.eventDefinitions);
	}

	private static int increase(int from, int to) {
		return Math.max(0, to - from);
	}

	private static boolean isUnconnected(FlowNode node) {
		boolean outsideNormalFlow = node instanceof Activity && ((Activity) node).isIsForCompensation()
				|| node instanceof SubProcess && ((SubProcess) node).isTriggeredByEvent();
		boolean needsIncoming = !(node instanceof StartEvent) && !(node instanceof BoundaryEvent);
		return !outsideNormalFlow && (needsIncoming && node.getIncoming().isEmpty()
				|| !(node instanceof EndEvent) && node.getOutgoing().isEmpty());
	}

	/**
	 * Checks if the type of the gateway differs from how the paths it joins were
	 * split.
	 */
	private static boolean isWrongJoin(Gateway gateway) {
		List<FlowNode> sources = new ArrayList<>();
		for (SequenceFlow flow : gateway.getIncoming()) {
			sources.add(flow.getSourceRef());
		}
		Gateway expected = BpmnPaths.createJoinFor(sources);
		return gateway instanceof ExclusiveGateway && !(expected instanceof ExclusiveGateway)
				|| gateway instanceof ParallelGateway && !(expected instanceof ParallelGateway)
				|| gateway instanceof InclusiveGateway && !(expected instanceof InclusiveGateway);
	}
}

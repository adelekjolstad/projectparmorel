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
	private final int harmfulJoinsAndSplitsWithoutGateway;
	private final int harmlessJoinsWithoutGateway;
	private final int wrongJoins;
	private final int pointlessGateways;
	private final int messageFlows;
	private final int eventDefinitions;
	private final List<String> startAndEndEventNames;

	private BpmnQuality(Resource model) {
		int unconnected = 0;
		int harmful = 0;
		int harmless = 0;
		int wrong = 0;
		int pointless = 0;
		int messages = 0;
		int definitions = 0;
		List<String> names = new ArrayList<>();
		for (Iterator<EObject> contents = model.getAllContents(); contents.hasNext();) {
			EObject content = contents.next();
			if (content instanceof MessageFlow && ((MessageFlow) content).getSourceRef() != null
					&& ((MessageFlow) content).getTargetRef() != null) {
				messages++;
			}
			if (content instanceof Event && BpmnRepairActions.hasDefinition((Event) content)) {
				definitions++;
			}
			if ((content instanceof StartEvent || content instanceof EndEvent) && ((Event) content).getName() != null
					&& !((Event) content).getName().trim().isEmpty()) {
				names.add(((Event) content).getName().trim());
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
				// A split without a gateway takes all the paths.
				harmful += out > 1 ? 1 : 0;
				if (in > 1 && isHarmlessWithoutGateway(node)) {
					harmless++;
				} else if (in > 1) {
					harmful++;
				}
			}
		}
		unconnectedNodes = unconnected;
		harmfulJoinsAndSplitsWithoutGateway = harmful;
		harmlessJoinsWithoutGateway = harmless;
		wrongJoins = wrong;
		pointlessGateways = pointless;
		messageFlows = messages;
		eventDefinitions = definitions;
		startAndEndEventNames = names;
	}

	public static BpmnQuality of(Resource model) {
		return new BpmnQuality(model);
	}

	/**
	 * Counts the defects that break the model or change what it does, and were not
	 * there before. Each kind is counted on its own, so that repairing one kind does
	 * not hide another.
	 */
	public int newSeriousDefectsSince(BpmnQuality before) {
		return increase(before.unconnectedNodes, unconnectedNodes)
				+ increase(before.harmfulJoinsAndSplitsWithoutGateway, harmfulJoinsAndSplitsWithoutGateway)
				+ increase(before.wrongJoins, wrongJoins) + increase(messageFlows, before.messageFlows)
				+ increase(eventDefinitions, before.eventDefinitions);
	}

	/**
	 * Counts the new defects that only make the model harder to read.
	 */
	public int newMinorDefectsSince(BpmnQuality before) {
		return increase(before.harmlessJoinsWithoutGateway, harmlessJoinsWithoutGateway)
				+ increase(before.pointlessGateways, pointlessGateways) + countLostNamesSince(before);
	}

	/**
	 * Counts the names of start and end events from before that no event has any
	 * more. A name is kept if it is part of another name, such as "A or B".
	 */
	private int countLostNamesSince(BpmnQuality before) {
		int lost = 0;
		for (String name : before.startAndEndEventNames) {
			if (startAndEndEventNames.stream().noneMatch(remaining -> remaining.contains(name))) {
				lost++;
			}
		}
		return lost;
	}

	/**
	 * Checks if paths can meet in the node without a gateway and behave the same:
	 * alternative paths, or an end event that does nothing when reached.
	 */
	private static boolean isHarmlessWithoutGateway(FlowNode node) {
		if (node instanceof EndEvent && !BpmnRepairActions.hasDefinition((EndEvent) node)) {
			return true;
		}
		return BpmnPaths.createJoinFor(sourcesOf(node)) instanceof ExclusiveGateway;
	}

	private static List<FlowNode> sourcesOf(FlowNode node) {
		List<FlowNode> sources = new ArrayList<>();
		for (SequenceFlow flow : node.getIncoming()) {
			sources.add(flow.getSourceRef());
		}
		return sources;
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
		Gateway expected = BpmnPaths.createJoinFor(sourcesOf(gateway));
		return gateway instanceof ExclusiveGateway && !(expected instanceof ExclusiveGateway)
				|| gateway instanceof ParallelGateway && !(expected instanceof ParallelGateway)
				|| gateway instanceof InclusiveGateway && !(expected instanceof InclusiveGateway);
	}
}

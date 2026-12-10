package no.hvl.projectparmorel.qlearning.bpmn;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;

import org.eclipse.bpmn2.Bpmn2Factory;
import org.eclipse.bpmn2.FlowNode;
import org.eclipse.bpmn2.Gateway;
import org.eclipse.bpmn2.InclusiveGateway;
import org.eclipse.bpmn2.ParallelGateway;
import org.eclipse.bpmn2.SequenceFlow;

/**
 * Looks at how paths through a process were split, to decide how they should be
 * joined. Paths are followed backwards along sequence flows only.
 */
class BpmnPaths {
	enum Split {
		EXCLUSIVE, INCLUSIVE, PARALLEL
	}

	private BpmnPaths() {
	}

	/**
	 * Creates the gateway that should join the paths to the nodes: parallel or
	 * inclusive if all of them were split that way, exclusive if they are
	 * alternatives, and inclusive if it is a mix.
	 */
	static Gateway createJoinFor(List<? extends FlowNode> nodes) {
		Set<Split> splits = new HashSet<>();
		for (int i = 0; i < nodes.size(); i++) {
			for (int j = i + 1; j < nodes.size(); j++) {
				splits.add(splitBetween(nodes.get(i), nodes.get(j)));
			}
		}
		Split split = splits.size() == 1 ? splits.iterator().next() : Split.INCLUSIVE;
		switch (split) {
		case PARALLEL:
			return Bpmn2Factory.eINSTANCE.createParallelGateway();
		case INCLUSIVE:
			return Bpmn2Factory.eINSTANCE.createInclusiveGateway();
		default:
			return Bpmn2Factory.eINSTANCE.createExclusiveGateway();
		}
	}

	/**
	 * Finds how the paths to the two nodes were split, at the closest node that
	 * leads to both. Paths without such a node, such as from different start events,
	 * are alternatives.
	 */
	static Split splitBetween(FlowNode first, FlowNode second) {
		Map<FlowNode, Integer> toFirst = distancesTo(first);
		Map<FlowNode, Integer> toSecond = distancesTo(second);
		FlowNode closest = null;
		int distance = Integer.MAX_VALUE;
		for (Map.Entry<FlowNode, Integer> entry : toFirst.entrySet()) {
			Integer other = toSecond.get(entry.getKey());
			if (other != null && entry.getValue() + other < distance) {
				closest = entry.getKey();
				distance = entry.getValue() + other;
			}
		}
		return closest == null ? Split.EXCLUSIVE : splitAt(closest);
	}

	private static Split splitAt(FlowNode node) {
		if (node instanceof ParallelGateway) {
			return Split.PARALLEL;
		}
		if (node instanceof InclusiveGateway) {
			return Split.INCLUSIVE;
		}
		if (node instanceof Gateway || node.getOutgoing().size() < 2) {
			return Split.EXCLUSIVE;
		}
		// Several flows out of a task or event: all are taken unless they have conditions.
		boolean conditional = node.getOutgoing().stream().anyMatch(flow -> flow.getConditionExpression() != null);
		return conditional ? Split.INCLUSIVE : Split.PARALLEL;
	}

	/**
	 * Gets the nodes that lead to the node, including itself, with the number of
	 * flows to it.
	 */
	private static Map<FlowNode, Integer> distancesTo(FlowNode node) {
		Map<FlowNode, Integer> distances = new LinkedHashMap<>();
		distances.put(node, 0);
		Queue<FlowNode> queue = new ArrayDeque<>();
		queue.add(node);
		while (!queue.isEmpty()) {
			FlowNode current = queue.remove();
			for (SequenceFlow flow : current.getIncoming()) {
				FlowNode source = flow.getSourceRef();
				if (source != null && !distances.containsKey(source)) {
					distances.put(source, distances.get(current) + 1);
					queue.add(source);
				}
			}
		}
		return distances;
	}
}

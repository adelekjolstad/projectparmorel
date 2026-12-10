package no.hvl.projectparmorel.qlearning.bpmn;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.eclipse.bpmn2.Activity;
import org.eclipse.bpmn2.BaseElement;
import org.eclipse.bpmn2.BoundaryEvent;
import org.eclipse.bpmn2.Bpmn2Factory;
import org.eclipse.bpmn2.EndEvent;
import org.eclipse.bpmn2.ExclusiveGateway;
import org.eclipse.bpmn2.FlowElement;
import org.eclipse.bpmn2.FlowNode;
import org.eclipse.bpmn2.ThrowEvent;
import org.eclipse.bpmn2.MessageFlow;
import org.eclipse.bpmn2.InteractionNode;
import org.eclipse.bpmn2.Gateway;
import org.eclipse.bpmn2.Event;
import org.eclipse.bpmn2.CatchEvent;
import org.eclipse.bpmn2.SequenceFlow;
import org.eclipse.bpmn2.StartEvent;
import org.eclipse.bpmn2.SubProcess;
import org.eclipse.dd.dc.Bounds;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.util.EcoreUtil;

/**
 * The hand-written repair actions for BPMN models.
 *
 * Every public method is an action. {@link BpmnActionExtractor} finds them by
 * reflection and offers all of them for every error; which error an action can
 * repair is not stated anywhere, the algorithm has to find out. A new action is
 * added by adding a public static method that takes a process and returns whether
 * it changed the model.
 */
public class BpmnRepairActions {
	private static final float EVENT_SIZE = 36;
	private static final float GATEWAY_SIZE = 50;
	private static final float SPACING = 50;
	private static final String START_NAME = "Process started";
	private static final String END_NAME = "Process ended";

	private BpmnRepairActions() {
	}

	/**
	 * Adds a start event that leads to all the nodes nothing leads to.
	 */
	public static boolean addStartEvent(org.eclipse.bpmn2.Process process) {
		List<FlowNode> firstNodes = new ArrayList<>();
		for (FlowNode node : getAll(process, FlowNode.class)) {
			if (node.getIncoming().isEmpty() && !(node instanceof StartEvent) && isPartOfNormalFlow(node)) {
				firstNodes.add(node);
			}
		}
		if (firstNodes.isEmpty()) {
			return false;
		}

		StartEvent event = Bpmn2Factory.eINSTANCE.createStartEvent();
		add(process, event, "StartEvent");
		event.setName(START_NAME);
		Bounds bounds = BpmnDiagrams.getBounds(firstNodes.get(0));
		if (bounds != null) {
			BpmnDiagrams.addShape(event, firstNodes.get(0), bounds.getX() - SPACING - EVENT_SIZE / 2,
					BpmnDiagrams.centerY(bounds), EVENT_SIZE);
		}
		FlowNode source = event;
		if (firstNodes.size() > 1) {
			source = addGatewayBeside(process, Bpmn2Factory.eINSTANCE.createExclusiveGateway(), event,
					-(GATEWAY_SIZE + EVENT_SIZE) / 2 - SPACING);
			addFlow(process, event, source);
		}
		for (FlowNode node : firstNodes) {
			addFlow(process, source, node);
		}
		return true;
	}

	/**
	 * Adds an end event that all the nodes leading nowhere lead to.
	 */
	public static boolean addEndEvent(org.eclipse.bpmn2.Process process) {
		List<FlowNode> lastNodes = new ArrayList<>();
		for (FlowNode node : getAll(process, FlowNode.class)) {
			if (node.getOutgoing().isEmpty() && !(node instanceof EndEvent) && isPartOfNormalFlow(node)) {
				lastNodes.add(node);
			}
		}
		if (lastNodes.isEmpty()) {
			return false;
		}

		EndEvent event = Bpmn2Factory.eINSTANCE.createEndEvent();
		add(process, event, "EndEvent");
		event.setName(END_NAME);
		Bounds bounds = BpmnDiagrams.getBounds(lastNodes.get(0));
		if (bounds != null) {
			BpmnDiagrams.addShape(event, lastNodes.get(0),
					bounds.getX() + bounds.getWidth() + SPACING + EVENT_SIZE / 2, BpmnDiagrams.centerY(bounds),
					EVENT_SIZE);
		}
		FlowNode target = event;
		if (lastNodes.size() > 1) {
			target = addGatewayBeside(process, BpmnPaths.createJoinFor(lastNodes), event,
					(GATEWAY_SIZE + EVENT_SIZE) / 2 + SPACING);
		}
		for (FlowNode node : lastNodes) {
			addFlow(process, node, target);
		}
		if (target != event) {
			addFlow(process, target, event);
		}
		return true;
	}

	/**
	 * Adds the gateway where the event is, and moves the event the given distance.
	 */
	private static Gateway addGatewayBeside(org.eclipse.bpmn2.Process process, Gateway gateway, FlowNode event,
			float distance) {
		add(process, gateway, "Gateway");
		Bounds bounds = BpmnDiagrams.getBounds(event);
		if (bounds != null) {
			BpmnDiagrams.addShape(gateway, event, BpmnDiagrams.centerX(bounds), BpmnDiagrams.centerY(bounds),
					GATEWAY_SIZE);
			BpmnDiagrams.moveHorizontally(event, distance);
		}
		return gateway;
	}

	/**
	 * Removes all start events but one, which takes over their outgoing flows.
	 */
	public static boolean removeExtraStartEvents(org.eclipse.bpmn2.Process process) {
		List<StartEvent> events = eventToKeepFirst(getAll(process, StartEvent.class));
		if (events.size() < 2) {
			return false;
		}
		events.get(0).setName(combineNames(events, START_NAME));
		moveOutgoingFlows(events, events.get(0));
		deleteAllButFirst(events);
		return true;
	}

	/**
	 * Removes all end events but one, which takes over their incoming flows.
	 */
	public static boolean removeExtraEndEvents(org.eclipse.bpmn2.Process process) {
		List<EndEvent> events = eventToKeepFirst(getAll(process, EndEvent.class));
		if (events.size() < 2) {
			return false;
		}
		events.get(0).setName(combineNames(events, END_NAME));
		moveIncomingFlows(events, events.get(0));
		deleteAllButFirst(events);
		return true;
	}

	/**
	 * Replaces the start events by one of them followed by an exclusive gateway,
	 * which chooses between the paths of the original start events. If they all lead
	 * to the same node, no gateway is needed.
	 */
	public static boolean mergeStartEvents(org.eclipse.bpmn2.Process process) {
		List<StartEvent> events = eventToKeepFirst(getAll(process, StartEvent.class));
		if (events.size() < 2) {
			return false;
		}
		Set<FlowNode> targets = new HashSet<>();
		for (StartEvent event : events) {
			event.getOutgoing().forEach(flow -> targets.add(flow.getTargetRef()));
		}
		if (targets.size() < 2) {
			return removeExtraStartEvents(process);
		}
		StartEvent kept = events.get(0);
		ExclusiveGateway gateway = Bpmn2Factory.eINSTANCE.createExclusiveGateway();
		add(process, gateway, "Gateway");
		Bounds bounds = BpmnDiagrams.getBounds(kept);
		if (bounds != null) {
			// The event moves left so the gateway can take its place.
			BpmnDiagrams.addShape(gateway, kept, BpmnDiagrams.centerX(bounds), BpmnDiagrams.centerY(bounds),
					GATEWAY_SIZE);
			BpmnDiagrams.moveHorizontally(kept, -(GATEWAY_SIZE + EVENT_SIZE) / 2 - SPACING);
		}
		kept.setName(combineNames(events, START_NAME));
		moveOutgoingFlows(events, gateway);
		deleteAllButFirst(events);
		addFlow(process, kept, gateway);
		return true;
	}

	/**
	 * Replaces the end events by a gateway, which joins the paths to the original
	 * end events, followed by one of them. The type of the gateway matches how the
	 * paths were split.
	 */
	public static boolean mergeEndEvents(org.eclipse.bpmn2.Process process) {
		List<EndEvent> events = eventToKeepFirst(getAll(process, EndEvent.class));
		if (events.size() < 2) {
			return false;
		}
		if (events.stream().mapToInt(event -> event.getIncoming().size()).sum() < 2) {
			return removeExtraEndEvents(process);
		}
		EndEvent kept = events.get(0);
		Gateway gateway = BpmnPaths.createJoinFor(events);
		add(process, gateway, "Gateway");
		Bounds bounds = BpmnDiagrams.getBounds(kept);
		if (bounds != null) {
			// The event moves right so the gateway can take its place.
			BpmnDiagrams.addShape(gateway, kept, BpmnDiagrams.centerX(bounds), BpmnDiagrams.centerY(bounds),
					GATEWAY_SIZE);
			BpmnDiagrams.moveHorizontally(kept, (GATEWAY_SIZE + EVENT_SIZE) / 2 + SPACING);
		}
		kept.setName(combineNames(events, END_NAME));
		moveIncomingFlows(events, gateway);
		deleteAllButFirst(events);
		addFlow(process, gateway, kept);
		return true;
	}

	/**
	 * Deletes the element, the sequence flows connected to it and their diagram
	 * elements. Not public, because it is offered as the generic delete action.
	 */
	static void delete(FlowElement element) {
		if (element instanceof FlowNode) {
			List<SequenceFlow> flows = new ArrayList<>(((FlowNode) element).getIncoming());
			flows.addAll(((FlowNode) element).getOutgoing());
			for (SequenceFlow flow : flows) {
				delete(flow);
			}
		}
		if (element instanceof Event) {
			// A message flow can not be left without its source or target.
			for (MessageFlow flow : getMessageFlows((Event) element)) {
				BpmnDiagrams.remove(flow);
				EcoreUtil.delete(flow, true);
			}
		}
		BpmnDiagrams.remove(element);
		EcoreUtil.delete(element, true);
	}

	/**
	 * Joins the different names of the events with "or", so that the event that is
	 * kept describes all of them.
	 */
	private static String combineNames(List<? extends FlowNode> events, String nameIfUnnamed) {
		Set<String> names = new LinkedHashSet<>();
		for (FlowNode event : events) {
			if (event.getName() != null && !event.getName().trim().isEmpty()) {
				names.add(event.getName().trim());
			}
		}
		return names.isEmpty() ? nameIfUnnamed : String.join(" or ", names);
	}

	/**
	 * Puts the first event with an event definition, such as message, error or
	 * terminate, first, since removing it would change what the process does.
	 */
	private static <T extends Event> List<T> eventToKeepFirst(List<T> events) {
		for (int i = 1; i < events.size() && !hasDefinition(events.get(0)); i++) {
			if (hasDefinition(events.get(i))) {
				events.add(0, events.remove(i));
			}
		}
		return events;
	}

	static boolean hasDefinition(Event event) {
		return event instanceof CatchEvent && !((CatchEvent) event).getEventDefinitions().isEmpty()
				|| event instanceof ThrowEvent && !((ThrowEvent) event).getEventDefinitions().isEmpty();
	}

	/**
	 * Deletes all the events but the first, which takes over their message flows.
	 */
	private static void deleteAllButFirst(List<? extends Event> nodes) {
		Event kept = nodes.get(0);
		for (Event node : nodes.subList(1, nodes.size())) {
			for (MessageFlow flow : getMessageFlows(node)) {
				boolean isSource = flow.getSourceRef() == node;
				if (isSource) {
					flow.setSourceRef((InteractionNode) kept);
				} else {
					flow.setTargetRef((InteractionNode) kept);
				}
				BpmnDiagrams.reconnectMessageFlow(flow, kept, isSource);
			}
			delete(node);
		}
	}

	/**
	 * Makes the outgoing flows of all the events start in the new source. Flows that
	 * would be duplicates are deleted instead.
	 */
	private static void moveOutgoingFlows(List<StartEvent> events, FlowNode newSource) {
		Set<FlowNode> targets = new HashSet<>();
		for (StartEvent event : events) {
			for (SequenceFlow flow : new ArrayList<>(event.getOutgoing())) {
				if (!targets.add(flow.getTargetRef())) {
					delete(flow);
				} else if (event != newSource) {
					flow.setSourceRef(newSource);
					BpmnDiagrams.reconnectSource(flow);
				}
			}
		}
	}

	/**
	 * Makes the incoming flows of all the events end in the new target. Duplicates
	 * are kept, since they can be the branches of a gateway.
	 */
	private static void moveIncomingFlows(List<EndEvent> events, FlowNode newTarget) {
		for (EndEvent event : events) {
			for (SequenceFlow flow : new ArrayList<>(event.getIncoming())) {
				if (event != newTarget) {
					flow.setTargetRef(newTarget);
					BpmnDiagrams.reconnectTarget(flow);
				}
			}
		}
	}

	/**
	 * Checks that the node is reached and left by sequence flows, unlike boundary
	 * events, event sub-processes and compensation activities.
	 */
	private static boolean isPartOfNormalFlow(FlowNode node) {
		return !(node instanceof BoundaryEvent)
				&& !(node instanceof SubProcess && ((SubProcess) node).isTriggeredByEvent())
				&& !(node instanceof Activity && ((Activity) node).isIsForCompensation());
	}

	private static List<MessageFlow> getMessageFlows(Event event) {
		List<MessageFlow> flows = new ArrayList<>();
		for (Iterator<EObject> contents = EcoreUtil.getRootContainer(event).eAllContents(); contents.hasNext();) {
			EObject content = contents.next();
			if (content instanceof MessageFlow && (((MessageFlow) content).getSourceRef() == event
					|| ((MessageFlow) content).getTargetRef() == event)) {
				flows.add((MessageFlow) content);
			}
		}
		return flows;
	}

	private static <T> List<T> getAll(org.eclipse.bpmn2.Process process, Class<T> type) {
		List<T> elements = new ArrayList<>();
		for (FlowElement element : process.getFlowElements()) {
			if (type.isInstance(element)) {
				elements.add(type.cast(element));
			}
		}
		return elements;
	}

	private static void addFlow(org.eclipse.bpmn2.Process process, FlowNode source, FlowNode target) {
		SequenceFlow flow = Bpmn2Factory.eINSTANCE.createSequenceFlow();
		flow.setSourceRef(source);
		flow.setTargetRef(target);
		add(process, flow, "Flow");
		BpmnDiagrams.addEdge(flow);
	}

	/**
	 * Adds the element to the process with an id that is not used in the model.
	 */
	private static void add(org.eclipse.bpmn2.Process process, FlowElement element, String idPrefix) {
		Set<String> usedIds = new HashSet<>();
		for (Iterator<EObject> contents = EcoreUtil.getRootContainer(process).eAllContents(); contents.hasNext();) {
			EObject content = contents.next();
			if (content instanceof BaseElement) {
				usedIds.add(((BaseElement) content).getId());
			}
		}
		int number = 1;
		while (usedIds.contains(idPrefix + "_new" + number)) {
			number++;
		}
		element.setId(idPrefix + "_new" + number);
		process.getFlowElements().add(element);
	}
}

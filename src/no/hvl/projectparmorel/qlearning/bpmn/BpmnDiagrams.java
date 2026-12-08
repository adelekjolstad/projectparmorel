package no.hvl.projectparmorel.qlearning.bpmn;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import org.eclipse.bpmn2.BaseElement;
import org.eclipse.bpmn2.FlowNode;
import org.eclipse.bpmn2.MessageFlow;
import org.eclipse.bpmn2.SequenceFlow;
import org.eclipse.bpmn2.di.BPMNEdge;
import org.eclipse.bpmn2.di.BPMNLabel;
import org.eclipse.bpmn2.di.BPMNPlane;
import org.eclipse.bpmn2.di.BPMNShape;
import org.eclipse.bpmn2.di.BpmnDiFactory;
import org.eclipse.dd.dc.Bounds;
import org.eclipse.dd.dc.DcFactory;
import org.eclipse.dd.dc.Point;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.util.EcoreUtil;

/**
 * Keeps the diagram part (BPMNDI) of a BPMN model consistent when elements are
 * added, moved or removed. All methods do nothing if the diagram does not show
 * the elements involved.
 */
class BpmnDiagrams {

	private BpmnDiagrams() {
	}

	/**
	 * Adds a shape in the same plane as the neighbour.
	 */
	static void addShape(FlowNode node, FlowNode neighbour, float centerX, float centerY, float size) {
		BPMNShape neighbourShape = find(neighbour, BPMNShape.class);
		if (neighbourShape == null || !(neighbourShape.eContainer() instanceof BPMNPlane)) {
			return;
		}
		Bounds bounds = DcFactory.eINSTANCE.createBounds();
		bounds.setX(centerX - size / 2);
		bounds.setY(centerY - size / 2);
		bounds.setWidth(size);
		bounds.setHeight(size);

		BPMNShape shape = BpmnDiFactory.eINSTANCE.createBPMNShape();
		shape.setId(node.getId() + "_di");
		shape.setBpmnElement(node);
		shape.setBounds(bounds);
		((BPMNPlane) neighbourShape.eContainer()).getPlaneElement().add(shape);
	}

	/**
	 * Adds an edge for a new sequence flow, drawn as a straight line or an elbow.
	 */
	static void addEdge(SequenceFlow flow) {
		BPMNShape source = find(flow.getSourceRef(), BPMNShape.class);
		Bounds from = getBounds(flow.getSourceRef());
		Bounds to = getBounds(flow.getTargetRef());
		if (from == null || to == null || !(source.eContainer() instanceof BPMNPlane)) {
			return;
		}
		BPMNEdge edge = BpmnDiFactory.eINSTANCE.createBPMNEdge();
		edge.setId(flow.getId() + "_di");
		edge.setBpmnElement(flow);

		float startX = from.getX() + from.getWidth();
		float middleX = (startX + to.getX()) / 2;
		edge.getWaypoint().add(createPoint(startX, centerY(from)));
		if (centerY(from) != centerY(to)) {
			edge.getWaypoint().add(createPoint(middleX, centerY(from)));
			edge.getWaypoint().add(createPoint(middleX, centerY(to)));
		}
		edge.getWaypoint().add(createPoint(to.getX(), centerY(to)));
		((BPMNPlane) source.eContainer()).getPlaneElement().add(edge);
	}

	/**
	 * Redraws the beginning of the edge after the source of the flow was changed.
	 */
	static void reconnectSource(SequenceFlow flow) {
		BPMNEdge edge = find(flow, BPMNEdge.class);
		Bounds bounds = getBounds(flow.getSourceRef());
		if (edge == null || bounds == null || edge.getWaypoint().size() < 2) {
			return;
		}
		edge.getWaypoint().remove(0);
		List<Point> connection = connect(bounds, edge.getWaypoint().get(0), true);
		for (Point point : connection) {
			edge.getWaypoint().add(0, point);
		}
	}

	/**
	 * Redraws the end of the edge after the target of the flow was changed.
	 */
	static void reconnectTarget(SequenceFlow flow) {
		BPMNEdge edge = find(flow, BPMNEdge.class);
		Bounds bounds = getBounds(flow.getTargetRef());
		if (edge == null || bounds == null || edge.getWaypoint().size() < 2) {
			return;
		}
		edge.getWaypoint().remove(edge.getWaypoint().size() - 1);
		edge.getWaypoint().addAll(connect(bounds, edge.getWaypoint().get(edge.getWaypoint().size() - 1), false));
	}

	/**
	 * Moves one end of the edge of a message flow to the top or bottom of the node,
	 * whichever faces the other end.
	 */
	static void reconnectMessageFlow(MessageFlow flow, FlowNode node, boolean isSource) {
		BPMNEdge edge = find(flow, BPMNEdge.class);
		Bounds bounds = getBounds(node);
		if (edge == null || bounds == null || edge.getWaypoint().size() < 2) {
			return;
		}
		int last = edge.getWaypoint().size() - 1;
		Point other = edge.getWaypoint().get(isSource ? last : 0);
		float y = other.getY() > centerY(bounds) ? bounds.getY() + bounds.getHeight() : bounds.getY();
		edge.getWaypoint().set(isSource ? 0 : last, createPoint(centerX(bounds), y));
	}

	/**
	 * Gets the points needed to get from the specified point to a shape, starting
	 * with the one closest to the point.
	 *
	 * @param atRightSide is true if a point level with the shape should be connected
	 *                    to the right side of it, false if to the left
	 */
	private static List<Point> connect(Bounds shape, Point point, boolean atRightSide) {
		List<Point> points = new ArrayList<>();
		float bottom = shape.getY() + shape.getHeight();
		if (point.getY() >= shape.getY() && point.getY() <= bottom) {
			points.add(createPoint(atRightSide ? shape.getX() + shape.getWidth() : shape.getX(), point.getY()));
		} else {
			points.add(createPoint(centerX(shape), point.getY()));
			points.add(createPoint(centerX(shape), point.getY() > bottom ? bottom : shape.getY()));
		}
		return points;
	}

	/**
	 * Removes the shape or edge that shows the element.
	 */
	static void remove(BaseElement element) {
		EObject shown = find(element, EObject.class);
		if (shown != null) {
			EcoreUtil.delete(shown, true);
		}
	}

	/**
	 * Moves a shape and its label horizontally, without moving its edges.
	 */
	static void moveHorizontally(FlowNode node, float distance) {
		Bounds bounds = getBounds(node);
		if (bounds != null) {
			bounds.setX(bounds.getX() + distance);
			BPMNLabel label = find(node, BPMNShape.class).getLabel();
			if (label != null && label.getBounds() != null) {
				label.getBounds().setX(label.getBounds().getX() + distance);
			}
		}
	}

	/**
	 * Gets the bounds of the shape that shows the node.
	 *
	 * @param node
	 * @return the bounds, or null if the node is not in the diagram
	 */
	static Bounds getBounds(FlowNode node) {
		BPMNShape shape = find(node, BPMNShape.class);
		return shape == null ? null : shape.getBounds();
	}

	static float centerX(Bounds bounds) {
		return bounds.getX() + bounds.getWidth() / 2;
	}

	static float centerY(Bounds bounds) {
		return bounds.getY() + bounds.getHeight() / 2;
	}

	private static Point createPoint(float x, float y) {
		Point point = DcFactory.eINSTANCE.createPoint();
		point.setX(x);
		point.setY(y);
		return point;
	}

	private static <T extends EObject> T find(BaseElement element, Class<T> type) {
		for (Iterator<EObject> contents = EcoreUtil.getRootContainer(element).eAllContents(); contents.hasNext();) {
			EObject candidate = contents.next();
			boolean showsElement = candidate instanceof BPMNShape
					&& ((BPMNShape) candidate).getBpmnElement() == element
					|| candidate instanceof BPMNEdge && ((BPMNEdge) candidate).getBpmnElement() == element;
			if (showsElement && type.isInstance(candidate)) {
				return type.cast(candidate);
			}
		}
		return null;
	}
}

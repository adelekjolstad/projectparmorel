package no.hvl.projectparmorel.qlearning.bpmn;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import no.hvl.projectparmorel.qlearning.Action;
import no.hvl.projectparmorel.qlearning.ActionExtractor;
import no.hvl.projectparmorel.qlearning.Error;
import no.hvl.projectparmorel.qlearning.SerializableMethod;
import no.hvl.projectparmorel.qlearning.knowledge.QTable;

/**
 * Extracts one common pool of actions: the hand-written ones, delete, and the
 * methods of the objects related to the errors.
 */
public class BpmnActionExtractor implements ActionExtractor {

	@Override
	public List<Action> extractActionsNotInQTableFor(QTable qTable, List<Error> errors) {
		Map<Integer, Action> actions = new LinkedHashMap<>();
		for (Error error : errors) {
			if (!qTable.containsErrorCode(error.getCode())) {
				addHandWrittenActions(actions);
				actions.putIfAbsent(BpmnAction.DELETE_ID, new BpmnAction(BpmnAction.DELETE_ID, "delete", null, 0));
				for (Object context : error.getContexts()) {
					addMethodsFrom(actions, context.getClass());
				}
			}
		}
		return new ArrayList<>(actions.values());
	}

	private void addHandWrittenActions(Map<Integer, Action> actions) {
		for (Method method : BpmnRepairActions.class.getMethods()) {
			if (Modifier.isStatic(method.getModifiers())) {
				addMethod(actions, method);
			}
		}
	}

	private void addMethodsFrom(Map<Integer, Action> actions, Class<?> context) {
		for (Method method : context.getMethods()) {
			if (methodCanPerformChange(method)) {
				addMethod(actions, method);
			}
		}
	}

	private void addMethod(Map<Integer, Action> actions, Method method) {
		actions.putIfAbsent(method.hashCode(),
				new BpmnAction(method.hashCode(), method.getName(), new SerializableMethod(method), 0));
	}

	/**
	 * Checks that the method actually can perform a change, with the same naming
	 * rules as for Ecore models.
	 *
	 * @param method
	 * @return true if the method can alter the model, false otherwise
	 */
	private boolean methodCanPerformChange(Method method) {
		String name = method.getName();
		return !name.startsWith("is") && !name.startsWith("get") && !name.startsWith("to") && !name.startsWith("e")
				&& !name.contains("Get") && !name.contains("Is") && !name.equals("dynamicGet")
				&& !name.equals("dynamicSet") && !name.equals("dynamicUnset") && !name.equals("hashCode")
				&& !name.equals("wait") && !name.equals("notify") && !name.equals("notifyAll");
	}
}

package no.hvl.projectparmorel.qlearning.bpmn;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.logging.Logger;

import org.eclipse.bpmn2.FlowElement;
import org.eclipse.emf.common.notify.NotificationChain;
import org.eclipse.emf.common.notify.impl.NotificationChainImpl;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.resource.Resource;
import org.eclipse.emf.ecore.util.EcoreUtil;

import no.hvl.projectparmorel.qlearning.Action;
import no.hvl.projectparmorel.qlearning.ActionExtractor;
import no.hvl.projectparmorel.qlearning.Error;
import no.hvl.projectparmorel.qlearning.ErrorExtractor;
import no.hvl.projectparmorel.qlearning.Model;
import no.hvl.projectparmorel.qlearning.ModelProcessor;
import no.hvl.projectparmorel.qlearning.ModelType;
import no.hvl.projectparmorel.qlearning.QModelFixer;
import no.hvl.projectparmorel.qlearning.knowledge.Knowledge;
import no.hvl.projectparmorel.qlearning.knowledge.QTable;

public class BpmnModelProcessor implements ModelProcessor {
	private static final Logger LOGGER = Logger.getLogger(QModelFixer.LOGGER_NAME);
	private Knowledge knowledge;
	private ErrorExtractor errorExtractor;
	private ActionExtractor actionExtractor;

	public BpmnModelProcessor(Knowledge knowledge) {
		this.knowledge = knowledge;
		errorExtractor = new BpmnErrorExtractor();
		actionExtractor = new BpmnActionExtractor();
	}

	/**
	 * Tries every action in every context of every error not in the Q-table, each
	 * time on a new copy of the model, and adds those that repair the error.
	 */
	@Override
	public Set<Integer> initializeQTableForErrorsInModel(Model model) {
		checkType(model);
		QTable qTable = knowledge.getQTable();
		List<Error> errors = errorExtractor.extractErrorsFrom(model.getRepresentation(), false);
		List<Action> possibleActions = actionExtractor.extractActionsNotInQTableFor(qTable, errors);

		Set<Integer> errorCodesInQTable = new HashSet<>();
		for (Error error : errors) {
			if (qTable.containsErrorCode(error.getCode())) {
				errorCodesInQTable.add(error.getCode());
			}
		}

		Set<Integer> unsupportedErrors = new HashSet<>();
		for (Error error : errors) {
			if (errorCodesInQTable.contains(error.getCode())) {
				continue;
			}
			LOGGER.info("Finding the actions that repair error " + error.getCode() + ". Each action is tried in each"
					+ " context on a copy of the model. Context 0 is the process, the others are the elements.");
			List<String> relevant = new ArrayList<>();
			int triedCombinations = 0;
			for (int contextId = 0; contextId < error.getContexts().size(); contextId++) {
				for (Action action : possibleActions) {
					Resource copy = (Resource) model.getRepresentationCopy();
					String tried = action.getName() + " in context " + contextId;
					triedCombinations++;
					if (apply(action, error, contextId, copy) && isRepaired(error, errors, copy)) {
						LOGGER.info("Relevant, repairs the error: " + tried);
						relevant.add(tried);
						if (!qTable.containsActionForErrorAndContext(error.getCode(), contextId, action.getId())) {
							qTable.setAction(error.getCode(), contextId,
									new BpmnAction(action.getId(), action.getName(), action.getMethod(), contextId));
						}
					}
				}
			}
			LOGGER.info("Tried " + triedCombinations + " combinations of action and context for error "
					+ error.getCode() + ". Kept in the Q-table: " + relevant);
			if (!qTable.containsErrorCode(error.getCode())) {
				unsupportedErrors.add(error.getCode());
			}
		}
		unsupportedErrors.removeIf(code -> qTable.containsErrorCode(code));
		return unsupportedErrors;
	}

	@Override
	public List<Error> tryApplyAction(Error error, Action action, Model model) {
		checkType(model);
		Resource resource = (Resource) model.getRepresentation();
		apply(action, error, action.getContextId(), resource);
		return errorExtractor.extractErrorsFrom(resource, false);
	}

	private void checkType(Model model) {
		if (model.getModelType() != ModelType.BPMN2) {
			throw new IllegalArgumentException("The model has to be a BPMN model.");
		}
	}

	/**
	 * Checks if there are fewer errors with the same code than before.
	 */
	private boolean isRepaired(Error error, List<Error> errorsBefore, Resource model) {
		return count(error.getCode(), errorExtractor.extractErrorsFrom(model, false)) < count(error.getCode(),
				errorsBefore);
	}

	private long count(int errorCode, List<Error> errors) {
		return errors.stream().filter(error -> error.getCode() == errorCode).count();
	}

	/**
	 * Applies the action to the object in the model that corresponds to the specified
	 * context of the error.
	 *
	 * @return true if the action could be applied, false otherwise
	 */
	private boolean apply(Action action, Error error, int contextId, Resource model) {
		// An action learned when there were more events is applied to the last one.
		int existingContextId = Math.min(contextId, error.getContexts().size() - 1);
		EObject object = findInModel((EObject) error.getContexts().get(existingContextId), model);
		if (object == null) {
			return false;
		}
		if (action.isDelete()) {
			if (!(object instanceof FlowElement)) {
				return false; // a process can not be deleted, as packages in Ecore models
			}
			BpmnRepairActions.delete((FlowElement) object);
			return true;
		}
		return invoke(action.getMethod().getMethod(), object);
	}

	/**
	 * Finds the object in the model in the same position as the context, which can
	 * be from another copy of the model.
	 */
	private EObject findInModel(EObject context, Resource model) {
		if (context.eResource() == model) {
			return context;
		}
		String path = EcoreUtil.getRelativeURIFragmentPath(EcoreUtil.getRootContainer(context), context);
		EObject object = EcoreUtil.getEObject(model.getContents().get(0), path);
		return object != null && object.eClass() == context.eClass() ? object : null;
	}

	private boolean invoke(Method method, EObject object) {
		try {
			if (Modifier.isStatic(method.getModifiers())) {
				Class<?>[] types = method.getParameterTypes();
				return types.length == 1 && types[0].isInstance(object)
						&& Boolean.TRUE.equals(method.invoke(null, object));
			}
			if (!method.getDeclaringClass().isInstance(object)) {
				return false;
			}
			Object[] arguments = getDefaultValues(method.getParameterTypes());
			if (arguments == null) {
				return false;
			}
			method.invoke(object, arguments);
			return true;
		} catch (IllegalAccessException | IllegalArgumentException | InvocationTargetException e) {
			return false;
		}
	}

	/**
	 * Gets values to call a method with.
	 *
	 * @return the values, or null if there is no default value for one of the types
	 */
	private Object[] getDefaultValues(Class<?>[] types) {
		Object[] values = new Object[types.length];
		for (int i = 0; i < types.length; i++) {
			if (types[i] == int.class) {
				values[i] = 1;
			} else if (types[i] == boolean.class) {
				values[i] = false;
			} else if (types[i] == String.class) {
				values[i] = "placeholder" + (int) (Math.random() * 1000000);
			} else if (types[i] == NotificationChain.class) {
				values[i] = new NotificationChainImpl();
			} else {
				return null;
			}
		}
		return values;
	}
}

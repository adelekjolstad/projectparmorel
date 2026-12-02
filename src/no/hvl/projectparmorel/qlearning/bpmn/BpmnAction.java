package no.hvl.projectparmorel.qlearning.bpmn;

import java.io.IOException;

import org.w3c.dom.Element;

import no.hvl.projectparmorel.qlearning.Action;
import no.hvl.projectparmorel.qlearning.SerializableMethod;

public class BpmnAction extends Action {

	public static final String TYPE = "BPMN2";
	/**
	 * The id of the generic delete action, the same as for Ecore.
	 */
	public static final int DELETE_ID = 99999;

	public BpmnAction() {
		super();
	}

	public BpmnAction(int id, String name, SerializableMethod method, int contextId) {
		super(id, name, method, contextId);
	}

	public BpmnAction(Element action) throws IOException {
		super(action);
	}

	@Override
	public boolean isDelete() {
		return id == DELETE_ID;
	}

	@Override
	protected String getActionType() {
		return TYPE;
	}
}

package no.hvl.projectparmorel.qlearning.bpmn;

import java.io.File;

import org.eclipse.emf.common.util.URI;
import org.eclipse.emf.ecore.resource.ResourceSet;

/**
 * Loads the BPMN models used in the tests.
 */
class BpmnTestModels {
	/**
	 * The folder with the models, relative to the root of ParmorelRunnable, which has to be the working directory.
	 */
	static final String FOLDER = "projectparmorel/test/no/hvl/projectparmorel/qlearning/bpmn/models";

	private BpmnTestModels() {
	}

	static BpmnModel load(String name) {
		return load(new File(FOLDER, name + ".bpmn"));
	}

	static BpmnModel load(File file) {
		ResourceSet resourceSet = BpmnQModelFixer.createResourceSet();
		URI uri = URI.createFileURI(file.getAbsolutePath());
		return new BpmnModel(resourceSet, resourceSet.getResource(uri, true), uri);
	}
}

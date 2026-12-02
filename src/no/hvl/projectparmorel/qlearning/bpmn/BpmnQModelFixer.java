package no.hvl.projectparmorel.qlearning.bpmn;

import java.io.File;
import java.util.List;

import org.eclipse.bpmn2.Bpmn2Package;
import org.eclipse.bpmn2.util.Bpmn2ResourceFactoryImpl;
import org.eclipse.emf.common.util.URI;
import org.eclipse.emf.ecore.resource.ResourceSet;
import org.eclipse.emf.ecore.resource.impl.ResourceSetImpl;

import no.hvl.projectparmorel.qlearning.ActionExtractor;
import no.hvl.projectparmorel.qlearning.ErrorExtractor;
import no.hvl.projectparmorel.qlearning.Model;
import no.hvl.projectparmorel.qlearning.ModelProcessor;
import no.hvl.projectparmorel.qlearning.QModelFixer;
import no.hvl.projectparmorel.qlearning.QSolution;
import no.hvl.projectparmorel.qlearning.reward.PreferenceOption;

public class BpmnQModelFixer extends QModelFixer {
	private URI uri;
	private ResourceSet resourceSet;

	public BpmnQModelFixer() {
		super();
		resourceSet = createResourceSet();
	}

	public BpmnQModelFixer(List<PreferenceOption> preferences) {
		super(preferences);
		resourceSet = createResourceSet();
	}

	/**
	 * Creates a resource set that can load BPMN models.
	 *
	 * @return a resource set with the BPMN resource factory registered
	 */
	public static ResourceSet createResourceSet() {
		Bpmn2Package.eINSTANCE.eClass();
		ResourceSet resourceSet = new ResourceSetImpl();
		resourceSet.getResourceFactoryRegistry().getExtensionToFactoryMap().put("bpmn",
				new Bpmn2ResourceFactoryImpl());
		return resourceSet;
	}

	@Override
	protected Model initializeModelFromFile() {
		uri = URI.createFileURI(originalModel.getAbsolutePath());
		return new BpmnModel(resourceSet, resourceSet.getResource(uri, true), uri);
	}

	@Override
	protected Model getModel(File model) {
		URI episodeModelUri = URI.createFileURI(model.getAbsolutePath());
		return new BpmnModel(resourceSet, resourceSet.getResource(episodeModelUri, true), uri);
	}

	@Override
	protected void updateRewardCalculator() {
		modelProcessor = new BpmnModelProcessor(knowledge);
	}

	@Override
	protected QSolution initializeSolution() {
		return new BpmnSolution();
	}

	@Override
	protected ActionExtractor initializeActionExtractor() {
		return new BpmnActionExtractor();
	}

	@Override
	protected ErrorExtractor initializeErrorExtractor() {
		return new BpmnErrorExtractor();
	}

	@Override
	protected ModelProcessor initializeModelProcessor() {
		return new BpmnModelProcessor(knowledge);
	}
}

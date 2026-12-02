package no.hvl.projectparmorel.qlearning.bpmn;

import java.io.IOException;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

import org.eclipse.emf.common.util.URI;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.resource.Resource;
import org.eclipse.emf.ecore.resource.ResourceSet;
import org.eclipse.emf.ecore.util.EcoreUtil.Copier;
import org.eclipse.emf.ecore.xmi.XMLResource;
import org.eclipse.emf.ecore.xmi.XMLResource.URIHandler;

import no.hvl.projectparmorel.qlearning.Model;
import no.hvl.projectparmorel.qlearning.ModelType;

public class BpmnModel implements Model {
	private Resource model;
	private Resource modelCopy;

	public BpmnModel(ResourceSet resourceSet, Resource model, URI destinationURI) {
		this.model = model;
		modelCopy = resourceSet.createResource(destinationURI);
	}

	@Override
	public Object getRepresentation() {
		return model;
	}

	@Override
	public Object getRepresentationCopy() {
		modelCopy.getContents().clear();

		Copier copier = new Copier();
		Collection<EObject> contents = copier.copyAll(model.getContents());
		// Without this, sequence flows in the copy would lose their source and target.
		copier.copyReferences();
		modelCopy.getContents().addAll(contents);

		return modelCopy;
	}

	@Override
	public void save() {
		try {
			Map<Object, Object> options = new HashMap<>();
			URIHandler defaultHandler = (URIHandler) ((XMLResource) model).getDefaultSaveOptions()
					.get(XMLResource.OPTION_URI_HANDLER);
			options.put(XMLResource.OPTION_URI_HANDLER, new PlainIdURIHandler(defaultHandler));
			model.save(options);
		} catch (IOException exception) {
			exception.printStackTrace();
		}
	}

	@Override
	public ModelType getModelType() {
		return ModelType.BPMN2;
	}

	/**
	 * Writes references within the model as "id". The BPMN2 library writes "#id" from
	 * the diagram elements when the target namespace has no prefix, which is not a
	 * valid QName, and other tools do not find the element.
	 */
	private static class PlainIdURIHandler implements URIHandler {
		private URIHandler defaultHandler;

		private PlainIdURIHandler(URIHandler defaultHandler) {
			this.defaultHandler = defaultHandler;
		}

		@Override
		public void setBaseURI(URI uri) {
			defaultHandler.setBaseURI(uri);
		}

		@Override
		public URI resolve(URI uri) {
			return defaultHandler.resolve(uri);
		}

		@Override
		public URI deresolve(URI uri) {
			URI result = defaultHandler.deresolve(uri);
			boolean isWithinModel = result.toString().startsWith("#") && !result.toString().startsWith("#/");
			return isWithinModel ? URI.createURI(result.fragment()) : result;
		}
	}
}

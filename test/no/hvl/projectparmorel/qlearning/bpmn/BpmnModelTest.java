package no.hvl.projectparmorel.qlearning.bpmn;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;

import org.eclipse.bpmn2.FlowNode;
import org.eclipse.bpmn2.SequenceFlow;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.resource.Resource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BpmnModelTest {

	@Test
	public void theSequenceFlowsInACopyConnectElementsInTheCopy() {
		Resource copy = (Resource) BpmnTestModels.load("g3_two_starts").getRepresentationCopy();
		int flows = 0;
		for (Iterator<EObject> contents = copy.getAllContents(); contents.hasNext();) {
			EObject object = contents.next();
			if (object instanceof SequenceFlow) {
				flows++;
				assertSame(copy, ((SequenceFlow) object).getSourceRef().eResource());
				assertSame(copy, ((SequenceFlow) object).getTargetRef().eResource());
			}
		}
		assertEquals(4, flows);
	}

	@Test
	public void aSavedModelReferencesElementsByPlainId(@TempDir Path folder) throws Exception {
		File file = folder.resolve("saved.bpmn").toFile();
		Files.copy(new File(BpmnTestModels.FOLDER, "g3_valid.bpmn").toPath(), file.toPath());
		BpmnTestModels.load(file).save();

		String saved = new String(Files.readAllBytes(file.toPath()), "UTF-8");
		assertTrue(saved.contains("bpmnElement=\"Start_1\""));
		assertFalse(saved.contains("bpmnElement=\"#"));
	}

	@Test
	public void sequenceFlowsAreConnectedWithoutIncomingAndOutgoingTags() {
		Resource model = (Resource) BpmnTestModels.load("scenarios/s11_without_incoming_outgoing")
				.getRepresentation();
		FlowNode split = (FlowNode) model.getEObject("Split");
		assertEquals(1, split.getIncoming().size());
		assertEquals(2, split.getOutgoing().size());
	}
}

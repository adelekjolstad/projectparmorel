package no.hvl.projectparmorel.qlearning.bpmn;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;

import no.hvl.projectparmorel.qlearning.knowledge.Knowledge;

/**
 * Sets the knowledge file in the working directory aside, so tests start without
 * knowledge, and puts it back when closed.
 */
class IsolatedKnowledge implements AutoCloseable {
	private final Path file = Paths.get(Knowledge.KNOWLEDGE_FILE_NAME);
	private final Path backup = Paths.get(Knowledge.KNOWLEDGE_FILE_NAME + ".bak");

	IsolatedKnowledge() throws IOException {
		// If there already is a backup, a run was interrupted and the backup is the real file.
		if (Files.exists(file) && !Files.exists(backup)) {
			Files.move(file, backup);
		}
		clear();
	}

	/**
	 * Deletes what has been learned since this was created.
	 */
	void clear() throws IOException {
		Files.deleteIfExists(file);
	}

	@Override
	public void close() throws IOException {
		clear();
		if (Files.exists(backup)) {
			Files.move(backup, file, StandardCopyOption.REPLACE_EXISTING);
		}
	}
}

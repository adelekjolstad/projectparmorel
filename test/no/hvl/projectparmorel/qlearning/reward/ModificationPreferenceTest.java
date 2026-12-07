package no.hvl.projectparmorel.qlearning.reward;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.Collections;

import org.junit.jupiter.api.Test;

import no.hvl.projectparmorel.qlearning.Error;
import no.hvl.projectparmorel.qlearning.ErrorExtractor;
import no.hvl.projectparmorel.qlearning.Model;

class ModificationPreferenceTest {
	private static final int WEIGHT = 150;

	@Test
	void rewardPreferenceScalesWithNumberOfFixedErrors() throws Exception {
		Preference preference = new RewardModificationOfModelPreference(WEIGHT);

		assertEquals(200, rewardFor(preference, 3, 1));
		assertEquals(300, rewardFor(preference, 3, 0));
		assertEquals(-WEIGHT, rewardFor(preference, 3, 2));
		assertEquals(0, rewardFor(preference, 3, 3));
		assertEquals(-WEIGHT, rewardFor(preference, 3, 4));
	}

	@Test
	void punishPreferenceScalesWithNumberOfFixedErrors() throws Exception {
		Preference preference = new PunishModificationOfModelPreference(WEIGHT);

		assertEquals(-200, rewardFor(preference, 3, 1));
		assertEquals(-300, rewardFor(preference, 3, 0));
		assertEquals(WEIGHT, rewardFor(preference, 3, 2));
		assertEquals(0, rewardFor(preference, 3, 3));
		assertEquals(WEIGHT, rewardFor(preference, 3, 4));
	}

	/**
	 * Gets the reward for an action that changes the number of errors in the model.
	 * The error extractor is replaced, so no real model is needed.
	 */
	private int rewardFor(Preference preference, int errorsBefore, int errorsAfter) throws Exception {
		int[] numberOfErrors = { errorsBefore };
		ErrorExtractor extractor = (model, includeUnsupported) -> Collections.nCopies(numberOfErrors[0], (Error) null);
		Field field = preference.getClass().getDeclaredField("errorExtractor");
		field.setAccessible(true);
		field.set(preference, extractor);

		Model model = (Model) Proxy.newProxyInstance(Model.class.getClassLoader(), new Class<?>[] { Model.class },
				(proxy, method, arguments) -> null);
		((InitializablePreference) preference).initializeBeforeApplyingAction(model);
		numberOfErrors[0] = errorsAfter;
		return preference.rewardActionForError(model, null, null);
	}
}

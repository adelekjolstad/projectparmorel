package no.hvl.projectparmorel.qlearning.reward;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import no.hvl.projectparmorel.qlearning.ecore.EcoreAction;

class HierarchyPreferenceTest {
	private static final int WEIGHT = 150;

	@Test
	void preferringHighRewardsHighContextsAndPunishesLowOnes() {
		Preference preference = new PreferRepairingHighInContextHierarchyPreference(WEIGHT);

		assertEquals(0, rewardFor(preference, 0));
		assertEquals(150, rewardFor(preference, 1));
		assertEquals(100, rewardFor(preference, 2));
		assertEquals(-111, rewardFor(preference, 3));
	}

	@Test
	void preferringLowRewardsLowContextsAndPunishesHighOnes() {
		Preference preference = new PreferRepairingLowInContextHierarchyPreference(WEIGHT);

		assertEquals(0, rewardFor(preference, 0));
		assertEquals(-111, rewardFor(preference, 1));
		assertEquals(100, rewardFor(preference, 2));
		assertEquals(150, rewardFor(preference, 3));
	}

	private int rewardFor(Preference preference, int contextId) {
		return preference.rewardActionForError(null, null, new EcoreAction(1, "action", null, contextId));
	}
}
